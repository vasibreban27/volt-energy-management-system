"""Verify deletion recovery using only the disposable Compose test project."""

import secrets
import urllib.request
import uuid

from smoke import Session, command, wait_until


def verify_deletion(origin, compose, model):
    assert model["name"].startswith("sd-docker-test-"), "Refusing to stop non-test services"
    admin = Session(origin)
    admin.api("POST", "/api/auth/login", {"username": "smoke-admin", "password": "SmokePassword123!"})

    def sql(service, query):
        container = command(*compose, "ps", "-q", service)
        env = model["services"][service]["environment"]
        return command("docker", "exec", container, "psql", "-U", env["POSTGRES_USER"],
                       "-d", env["POSTGRES_DB"], "-At", "-v", "ON_ERROR_STOP=1", "-c", query)

    def completed(user_id):
        wait_until(lambda: sql("auth-db", f"SELECT step FROM account_deletions WHERE user_id='{user_id}'")
                   == "COMPLETED", "account deletion completion", seconds=180)

    suffix = uuid.uuid4().hex[:8]
    credentials = {"username": "delete-" + suffix, "firstName": "Deletion", "lastName": "Test",
                   "email": "delete-" + suffix + "@example.com", "role": "CLIENT",
                   "password": secrets.token_urlsafe(20)}
    user = admin.api("POST", "/api/auth/admin/users", credentials, 201)
    user_id = user["id"]
    account_id = sql("auth-db", f"SELECT id FROM auth_accounts WHERE user_id='{user_id}'")
    client = Session(origin)
    client.api("POST", "/api/auth/login", credentials)
    devices = []
    for index in range(2):
        device = admin.api("POST", "/api/devices", {"name": f"Deletion meter {index}",
                           "description": None, "address": None, "maxConsumption": 2}, 201)
        admin.api("PUT", f"/api/devices/{device['id']}/user", {"userId": user_id})
        devices.append(device)

    admin.api("DELETE", f"/api/users/{user_id}", expected=403)
    command(*compose, "stop", "device-service")
    admin.api("DELETE", f"/api/auth/admin/users/{user_id}", expected=202)
    admin.api("DELETE", f"/api/auth/admin/users/{user_id}", expected=202)
    wait_until(lambda: int(sql("auth-db", f"SELECT attempts FROM account_deletions WHERE user_id='{user_id}'")) > 0,
               "persisted device cleanup failure")
    assert sql("auth-db", f"SELECT enabled FROM auth_accounts WHERE user_id='{user_id}'") == "f"
    assert sql("auth-db", f"SELECT count(*) FROM refresh_tokens WHERE account_id='{account_id}' AND revoked_at IS NULL") == "0"
    assert sql("user-db", f"SELECT count(*) FROM users WHERE id='{user_id}'") == "1"
    client.api("POST", "/api/auth/refresh", expected=401)
    client.api("POST", "/api/auth/login", credentials, 401)
    print("Deletion accepted while device-service is down; account blocked and sessions revoked.", flush=True)

    command(*compose, "restart", "auth-service")
    wait_until(lambda: urllib.request.urlopen(origin + "/api/auth/csrf", timeout=3).status == 200,
               "auth-service restart", seconds=180)
    assert sql("auth-db", f"SELECT step FROM account_deletions WHERE user_id='{user_id}'") == "DEVICES"

    command(*compose, "stop", "user-service")
    command(*compose, "start", "device-service")
    wait_until(lambda: sql("auth-db", f"SELECT step FROM account_deletions WHERE user_id='{user_id}'") == "PROFILE",
               "persisted profile cleanup failure", seconds=180)
    assert sql("device-db", f"SELECT count(*) FROM devices WHERE user_id='{user_id}'") == "0"
    assert sql("auth-db", f"SELECT count(*) FROM auth_accounts WHERE user_id='{user_id}'") == "1"
    command(*compose, "up", "-d", "--no-deps", "--no-build", "--wait", "--wait-timeout", "180", "user-service")
    completed(user_id)
    assert sql("user-db", f"SELECT count(*) FROM users WHERE id='{user_id}'") == "0"
    assert sql("auth-db", f"SELECT count(*) FROM auth_accounts WHERE user_id='{user_id}'") == "0"
    assert sql("auth-db", f"SELECT count(*) FROM refresh_tokens WHERE account_id='{account_id}'") == "0"
    for device in devices:
        saved = admin.send("GET", f"/api/devices/{device['id']}")
        assert saved["userId"] is None
    admin.api("PUT", f"/api/devices/{devices[0]['id']}/user", {"userId": user_id}, 409)
    admin.api("DELETE", f"/api/auth/admin/users/{user_id}", expected=200)
    print("Restart and user-service failure recovered; devices preserved, profile/credentials/tokens removed.", flush=True)

    profile = admin.api("POST", "/api/users", {key: value for key, value in
                        {**credentials, "username": "profile-" + suffix, "email": "profile-" + suffix + "@example.com"}.items()
                        if key != "password"}, 201)
    admin.api("DELETE", f"/api/auth/admin/users/{profile['id']}", expected=202)
    completed(profile["id"])
    backup = admin.api("POST", "/api/auth/admin/users", {**credentials, "username": "admin-" + suffix,
                       "email": "admin-" + suffix + "@example.com", "role": "ADMIN"}, 201)
    self_session = Session(origin)
    self_session.api("POST", "/api/auth/login", {"username": backup["username"], "password": credentials["password"]})
    self_session.api("DELETE", f"/api/auth/admin/users/{backup['id']}", expected=202)
    self_session.send("GET", "/api/auth/me", expected=401)
    completed(backup["id"])
    print("Profile-only users and administrator self-deletion also complete without a live caller session.", flush=True)
