"""Generate the editable deployment diagram and its PNG preview."""
from pathlib import Path
from xml.etree import ElementTree as ET
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
W, H = 2400, 1550
FONT = "C:/Windows/Fonts/arial.ttf"
BOLD = "C:/Windows/Fonts/arialbd.ttf"

def font(size, bold=False):
    return ImageFont.truetype(BOLD if bold else FONT, size)

img = Image.new("RGB", (W, H), "#f8fafc")
draw = ImageDraw.Draw(img)
mxfile = ET.Element("mxfile", host="app.diagrams.net", version="28.2.8")
diagram = ET.SubElement(mxfile, "diagram", name="Deployment tema 3", id="deployment-theme-3")
model = ET.SubElement(diagram, "mxGraphModel", dx="1400", dy="900", grid="1", gridSize="10", page="1", pageScale="1", pageWidth=str(W), pageHeight=str(H))
root = ET.SubElement(model, "root")
ET.SubElement(root, "mxCell", id="0")
ET.SubElement(root, "mxCell", id="1", parent="0")

def label(id, text, x, y, w, h, size=22, color="#334155", bold=False):
    cell = ET.SubElement(root, "mxCell", id=id, value=text, style=f"text;html=1;whiteSpace=wrap;align=left;verticalAlign=middle;fontFamily=Arial;fontSize={size};fontColor={color};fontStyle={1 if bold else 0};", vertex="1", parent="1")
    ET.SubElement(cell, "mxGeometry", x=str(x), y=str(y), width=str(w), height=str(h), **{"as": "geometry"})
    draw.text((x, y + (h-size)//2), text, fill=color, font=font(size, bold))

def band(id, title, y, h, color):
    cell = ET.SubElement(root, "mxCell", id=id, value="", style=f"rounded=1;arcSize=2;fillColor={color};strokeColor=#cbd5e1;strokeWidth=1;", vertex="1", parent="1")
    ET.SubElement(cell, "mxGeometry", x="40", y=str(y), width="2320", height=str(h), **{"as": "geometry"})
    draw.rounded_rectangle((40,y,2360,y+h), radius=16, fill=color, outline="#cbd5e1", width=2)
    label(id+"-title", title, 65, y+14, 2200, 38, 24, "#0f172a", True)

def card(id, title, detail, x, y, w=310, h=100, fill="#ffffff", stroke="#64748b"):
    cell = ET.SubElement(root, "mxCell", id=id, value=f"<b>{title}</b><br>{detail}", style=f"rounded=1;arcSize=10;whiteSpace=wrap;html=1;align=center;verticalAlign=middle;spacing=8;fontFamily=Arial;fontSize=18;fontColor=#0f172a;fillColor={fill};strokeColor={stroke};strokeWidth=2;", vertex="1", parent="1")
    ET.SubElement(cell, "mxGeometry", x=str(x), y=str(y), width=str(w), height=str(h), **{"as": "geometry"})
    draw.rounded_rectangle((x,y,x+w,y+h), radius=12, fill=fill, outline=stroke, width=3)
    tw=draw.textbbox((0,0),title,font=font(23,True))[2]
    dw=draw.textbbox((0,0),detail,font=font(17))[2]
    draw.text((x+(w-tw)/2,y+20),title,font=font(23,True),fill="#0f172a")
    draw.text((x+(w-dw)/2,y+58),detail,font=font(17),fill="#475569")

def arrow(id, source, target, text, x1,y1,x2,y2, lx,ly, lw=230):
    cell=ET.SubElement(root,"mxCell",id=id,value="",style="endArrow=block;html=1;rounded=1;strokeColor=#475569;strokeWidth=2;",edge="1",parent="1",source=source,target=target)
    ET.SubElement(cell,"mxGeometry",relative="1",**{"as":"geometry"})
    draw.line((x1,y1,x2,y2),fill="#475569",width=3)
    import math
    a=math.atan2(y2-y1,x2-x1)
    pts=[(x2,y2),(x2-14*math.cos(a-.5),y2-14*math.sin(a-.5)),(x2-14*math.cos(a+.5),y2-14*math.sin(a+.5))]
    draw.polygon(pts,fill="#475569")
    label(id+"-label",text,lx,ly,lw,28,16,"#334155")

label("heading","Energy Management System — deployment tema 3",50,20,2200,52,36,"#0f172a",True)
label("subtitle","Docker Compose: energy-management-app  |  retea comuna: sd-proxy  |  21 containere",52,76,2200,32,21)
band("access","Acces si rutare",135,220,"#e0f2fe")
card("browser","Browser","SPA + WebSocket",95,225,320,95,"#fff","#0284c7")
card("traefik","reverse-proxy","Traefik 3.6 / :8000",595,225,350,95,"#fff","#0284c7")
card("frontend","frontend","Nginx / :80",1125,225,320,95,"#fff","#0284c7")
label("routes","API /api/* si /ws/* sunt rutate de Traefik catre serviciile de mai jos",1490,230,800,80,20)
arrow("a-browser","browser","traefik","HTTP / WebSocket",415,273,595,273,425,235,165)
arrow("a-front","traefik","frontend","SPA",945,273,1125,273,1000,235,90)

band("apps","Servicii aplicatie — containere separate",385,260,"#f1f5f9")
for args in [
 ("auth","auth-service","HTTP :8083",75,465),
 ("user","user-service","HTTP :8081",465,465),
 ("device","device-service","HTTP :8082",855,465),
 ("support","customer-support-service","HTTP :8086 / WS chat",1245,465),
 ("ws","websocket-service","WS alerts + support / :8085",1725,465),
]: card(*args,w=310 if args[0]!="support" and args[0]!="ws" else 390,h=110,fill="#ffffff",stroke="#64748b")
label("route-list","Traefik: /api/auth → auth  ·  /api/users → user  ·  /api/devices → device  ·  /api/consumption → monitoring  ·  /api/support + /ws/chat → support  ·  /ws/alerts + /ws/support → WebSocket",70,605,2240,32,18)

band("databases","Persistenta — fiecare serviciu cu baza proprie; cele 3 replici monitoring impart o singura baza",680,220,"#ecfdf5")
for args in [
 ("auth-db","auth-db","PostgreSQL 17",75,765),
 ("user-db","user-db","PostgreSQL 17",465,765),
 ("device-db","device-db","PostgreSQL 17",855,765),
 ("support-db","support-db","PostgreSQL 17",1245,765),
 ("monitor-db","monitoring-db","PostgreSQL 17 / shared",1725,765),
]: card(*args,w=310 if args[0] not in ("support-db","monitor-db") else 390,h=95,fill="#fff",stroke="#16a34a")

band("pipeline","Masuratori, distributie si alerte",930,400,"#fef3c7")
for id,title,x in [("sim1","simulator",75),("sim2","simulator-2",405),("sim3","simulator-3",735)]: card(id,title,"partitie dispozitive",x,1010,290,90,"#fff","#d97706")
card("sync","sync-rabbitmq","evenimente user/device",1070,1010,310,90,"#fff","#d97706")
card("data","data-rabbitmq","citiri + alerte + suport",1450,1010,370,90,"#fff","#d97706")
card("balancer","load-balancing-service","deviceId → coada 1/2/3",1910,1010,390,90,"#fff","#d97706")
for id,title,x in [("mon1","monitoring-service",980),("mon2","monitoring-2",1390),("mon3","monitoring-3",1800)]: card(id,title,"HTTP :8084 / ingest",x,1185,360,90,"#fff","#d97706")
label("flow1","simulator ×3 → meter.readings.queue → load-balancing-service → ingest.monitoring.1 / .2 / .3 → monitoring ×3",75,1120,2200,36,21,"#92400e",True)
label("flow2","monitoring → alert events → data-rabbitmq → websocket-service → /ws/alerts  |  support → reply events → /ws/support",75,1300,2200,32,19,"#92400e")

band("external","Servicii externe si volume Docker",1365,130,"#f5f3ff")
label("external-note","Google OAuth2 pentru autentificare  ·  Gemini pentru raspunsuri AI  ·  volume persistente pentru 5 baze PostgreSQL si 2 brokeri RabbitMQ",75,1430,2240,32,21)

ET.indent(mxfile,space="  ")
ET.ElementTree(mxfile).write(ROOT/"deployment-diagram.drawio",encoding="utf-8",xml_declaration=True)
img.save(ROOT/"deployment-diagram.drawio.png")
