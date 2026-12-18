"""Build the editable Volt deployment diagram and its PNG preview."""
from pathlib import Path
from xml.etree import ElementTree as ET
from PIL import Image, ImageDraw, ImageFont
import math

OUT = Path(__file__).resolve().parents[1]
W, H = 2700, 1790
FONT = "C:/Windows/Fonts/arial.ttf"
BOLD = "C:/Windows/Fonts/arialbd.ttf"

def ft(n, bold=False):
    return ImageFont.truetype(BOLD if bold else FONT, n)

palette = {
    "access": ("#e0f2fe", "#0284c7"),
    "service": ("#ecfdf5", "#059669"),
    "database": ("#eff6ff", "#2563eb"),
    "broker": ("#fff7ed", "#ea580c"),
    "syncbroker": ("#f0fdfa", "#0f766e"),
    "simulator": ("#fef3c7", "#d97706"),
    "monitor": ("#f5f3ff", "#7c3aed"),
}
cards = []
edges = []
notes = []

def card(id, title, detail, x, y, w=360, h=100, kind="service"):
    cards.append((id, title, detail, x, y, w, h, kind))

def edge(id, source, target, points, color, label="", lx=0, ly=0):
    edges.append((id, source, target, points, color, label, lx, ly))

def note(id, text, x, y, size=20, color="#475569", bold=False):
    notes.append((id, text, x, y, size, color, bold))

card("browser", "Browser", "React SPA + WebSocket", 100, 175, kind="access")
card("gateway", "reverse-proxy", "Traefik 3.6 / :8000", 620, 175, kind="access")
card("frontend", "frontend", "Nginx / HTTP :80", 1140, 175, kind="access")
card("google", "Google OAuth2", "External identity provider", 1660, 175, kind="access")
card("gemini", "Gemini", "External AI provider", 2180, 175, kind="access")

for id, title, detail, x in [
    ("auth", "auth-service", "HTTP :8083", 100),
    ("user", "user-service", "HTTP :8081", 620),
    ("device", "device-service", "HTTP :8082", 1140),
    ("support", "customer-support-service", "HTTP :8086 + /ws/chat", 1660),
    ("websocket", "websocket-service", "HTTP :8085 + /ws/*", 2180),
]: card(id, title, detail, x, 475)

for id, title, x in [
    ("authdb", "auth-db", 100), ("userdb", "user-db", 620),
    ("devicedb", "device-db", 1140), ("supportdb", "support-db", 1660),
]: card(id, title, "PostgreSQL 17 / persistent volume", x, 725, kind="database")

card("sync", "sync-rabbitmq", "User and device events", 100, 1020, kind="syncbroker")
card("data", "data-rabbitmq", "Readings, alerts, support replies", 620, 1020, kind="broker")
card("balancer", "load-balancing-service", "deviceId → queues 1 / 2 / 3", 1140, 1020, kind="broker")
for id, title, x in [("sim1", "simulator", 100), ("sim2", "simulator-2", 490), ("sim3", "simulator-3", 880)]:
    card(id, title, "Device partition / headless", x, 1270, w=330, kind="simulator")
for id, title, x, queue in [
    ("mon1", "monitoring-service", 1350, "ingest.monitoring.1"),
    ("mon2", "monitoring-2", 1770, "ingest.monitoring.2"),
    ("mon3", "monitoring-3", 2190, "ingest.monitoring.3"),
]: card(id, title, "HTTP :8084 / " + queue, x, 1270, kind="monitor")
card("monitoringdb", "monitoring-db", "PostgreSQL 17 / shared database", 1770, 1530, kind="database")

# Access and HTTP routes. The long horizontal line is a routing bus, not a container.
edge("browser-gateway", "browser", "gateway", [(460,225),(620,225)], "#0284c7")
edge("gateway-frontend", "gateway", "frontend", [(980,225),(1140,225)], "#0284c7")
edge("gateway-bus", "gateway", "auth", [(800,275),(800,395),(280,395),(280,475)], "#0284c7")
for id, x in [("user",800),("device",1320),("support",1840),("websocket",2360)]:
    edge("route-"+id, "gateway", id, [(800,395),(x,395),(x,475)], "#0284c7")
edge("google-auth", "google", "auth", [(1840,275),(1840,330),(280,330),(280,475)], "#94a3b8")
edge("gemini-support", "gemini", "support", [(2360,275),(2360,350),(1840,350),(1840,475)], "#94a3b8")

for a,b,x in [("auth","authdb",280),("user","userdb",800),("device","devicedb",1320),("support","supportdb",1840)]:
    edge(a+"-db",a,b,[(x,575),(x,725)],"#2563eb")
edge("user-sync","user","sync",[(980,525),(1050,525),(1050,895),(280,895),(280,1020)],"#0f766e")
edge("device-sync","device","sync",[(1500,525),(1560,525),(1560,910),(310,910),(310,1020)],"#0f766e")
edge("sync-device","sync","device",[(460,1060),(500,1060),(500,930),(1530,930),(1530,525),(1500,525)],"#0f766e")
edge("support-data","support","data",[(2020,520),(2080,520),(2080,880),(800,880),(800,1020)],"#ea580c")
edge("data-websocket","data","websocket",[(980,1050),(1020,1050),(1020,945),(2600,945),(2600,525),(2540,525)],"#ea580c")

# Measurement ingestion and the stable 1:3 partitioning.
edge("sync-sim","sync","sim1",[(280,1120),(280,1270)],"#0f766e")
edge("sync-sim2","sync","sim2",[(300,1120),(300,1160),(655,1160),(655,1270)],"#0f766e")
edge("sync-sim3","sync","sim3",[(320,1120),(320,1145),(1045,1145),(1045,1270)],"#0f766e")
for id,x in [("mon1",1530),("mon2",1950),("mon3",2370)]:
    edge("sync-"+id,"sync",id,[(460,1085),(470,1085),(470,1215),(x,1215),(x,1270)],"#0f766e")
for id,x in [("sim1",265),("sim2",655),("sim3",1045)]:
    edge(id+"-data",id,"data",[(x,1270),(x,1190),(800,1190),(800,1120)],"#d97706")
edge("data-balancer","data","balancer",[(980,1070),(1140,1070)],"#ea580c")
for id,x in [("mon1",1530),("mon2",1950),("mon3",2370)]:
    edge("balancer-"+id,"balancer",id,[(1320,1120),(1320,1190),(x,1190),(x,1270)],"#7c3aed")
for id,x in [("mon1",1530),("mon2",1950),("mon3",2370)]:
    edge(id+"-db",id,"monitoringdb",[(x,1370),(x,1450),(1950,1450),(1950,1530)],"#2563eb")
edge("monitor-alerts","mon3","data",[(2550,1320),(2620,1320),(2620,960),(800,960),(800,1020)],"#ea580c")

note("title", "Volt Energy Management System", 76, 35, 38, "#0f172a", True)
note("sub", "Local deployment · Docker Compose energy-management-app · 21 containers", 78, 89, 21)
note("access-title", "ACCESS AND EXTERNAL SERVICES", 80, 140, 18, "#0369a1", True)
note("service-title", "HTTP AND WEBSOCKET SERVICES · sd-proxy network", 80, 430, 18, "#047857", True)
note("db-title", "PERSISTENCE", 80, 680, 18, "#1d4ed8", True)
note("pipeline-title", "MESSAGING AND LOAD BALANCING", 80, 970, 18, "#c2410c", True)
note("pipeline-detail", "Simulators ×3 → data-rabbitmq → load-balancing-service → three ingest queues → monitoring ×3", 80, 1655, 18, "#92400e")
note("sync-detail", "sync-rabbitmq carries user events to device-service and device events to the simulators and monitoring", 80, 1680, 17, "#92400e")
note("monitor-title", "THREE MONITORING REPLICAS · one shared database", 1350, 1230, 18, "#6d28d9", True)
note("alerts-route", "Alerts from monitoring ×3", 1820, 966, 16, "#c2410c")
note("footer", "Alerts · monitoring → data-rabbitmq → websocket-service → browser    |    AI support · customer-support-service → data-rabbitmq → websocket-service", 80, 1720, 17)

assert len(cards) - 3 == 21  # Browser, Google and Gemini are external to Docker.

mx = ET.Element("mxfile", host="app.diagrams.net", version="28.2.8")
diagram=ET.SubElement(mx,"diagram",name="Local deployment",id="deployment-theme-3")
model=ET.SubElement(diagram,"mxGraphModel",dx="1400",dy="900",grid="1",gridSize="10",page="1",pageScale="1",pageWidth=str(W),pageHeight=str(H))
root=ET.SubElement(model,"root")
ET.SubElement(root,"mxCell",id="0")
ET.SubElement(root,"mxCell",id="1",parent="0")

for id,source,target,pts,color,label,lx,ly in edges:
    cell=ET.SubElement(root,"mxCell",id=id,value="",style=f"edgeStyle=orthogonalEdgeStyle;rounded=0;html=1;endArrow=block;strokeColor={color};strokeWidth=2;",edge="1",parent="1",source=source,target=target)
    g=ET.SubElement(cell,"mxGeometry",relative="1",**{"as":"geometry"})
    if len(pts)>2:
        arr=ET.SubElement(g,"Array",**{"as":"points"})
        for x,y in pts[1:-1]: ET.SubElement(arr,"mxPoint",x=str(x),y=str(y))

for id,title,detail,x,y,w,h,kind in cards:
    fill,stroke=palette[kind]
    value=f"<div style='font-size:21px'><b>{title}</b></div><div style='font-size:15px;color:#475569'>{detail}</div>"
    cell=ET.SubElement(root,"mxCell",id=id,value=value,style=f"rounded=1;arcSize=8;whiteSpace=wrap;html=1;align=center;verticalAlign=middle;spacing=7;fontFamily=Arial;fontSize=18;fontColor=#0f172a;fillColor={fill};strokeColor={stroke};strokeWidth=2;",vertex="1",parent="1")
    ET.SubElement(cell,"mxGeometry",x=str(x),y=str(y),width=str(w),height=str(h),**{"as":"geometry"})

for id,text,x,y,size,color,bold in notes:
    cell=ET.SubElement(root,"mxCell",id=id,value=text,style=f"text;html=1;whiteSpace=wrap;align=left;verticalAlign=middle;fontFamily=Arial;fontSize={size};fontColor={color};fontStyle={1 if bold else 0};",vertex="1",parent="1")
    ET.SubElement(cell,"mxGeometry",x=str(x),y=str(y),width=str(W-x-60),height=str(size+15),**{"as":"geometry"})

ET.indent(mx,space="  ")
ET.ElementTree(mx).write(OUT/"deployment-diagram.drawio",encoding="utf-8",xml_declaration=True)

im=Image.new("RGB",(W,H),"#ffffff")
d=ImageDraw.Draw(im)
for y1,y2,fill in [(125,330,"#f0f9ff"),(405,620,"#f0fdf4"),(655,875,"#eff6ff"),(940,1645,"#fffbeb")]:
    d.rounded_rectangle((45,y1,W-45,y2),radius=18,fill=fill,outline="#cbd5e1",width=2)

for id,source,target,pts,color,label,lx,ly in edges:
    d.line(pts,fill=color,width=3,joint="curve")
    x1,y1=pts[-2];x2,y2=pts[-1]
    a=math.atan2(y2-y1,x2-x1)
    d.polygon([(x2,y2),(x2-14*math.cos(a-.5),y2-14*math.sin(a-.5)),(x2-14*math.cos(a+.5),y2-14*math.sin(a+.5))],fill=color)
    if label:d.text((lx,ly),label,font=ft(15),fill=color)

for id,title,detail,x,y,w,h,kind in cards:
    fill,stroke=palette[kind]
    d.rounded_rectangle((x,y,x+w,y+h),radius=12,fill=fill,outline=stroke,width=3)
    tfont=ft(23,True) if len(title)<23 else ft(21,True)
    dw=d.textbbox((0,0),title,font=tfont)[2]
    ew=d.textbbox((0,0),detail,font=ft(16))[2]
    d.text((x+(w-dw)/2,y+22),title,font=tfont,fill="#0f172a")
    d.text((x+(w-ew)/2,y+62),detail,font=ft(16),fill="#475569")

for id,text,x,y,size,color,bold in notes:
    d.text((x,y),text,font=ft(size,bold),fill=color)

im.save(OUT/"deployment-diagram.drawio.png")
