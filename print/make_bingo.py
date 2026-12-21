import random
from reportlab.pdfgen import canvas
from reportlab.lib.units import mm
from reportlab.lib.colors import HexColor, white, black
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
import os
F=os.path.join(os.path.dirname(os.path.abspath(__file__)),"..","app","app","src","main","assets","fonts","")
pdfmetrics.registerFont(TTFont("Neon",F+"TiltNeon.ttf"))
pdfmetrics.registerFont(TTFont("Grot",F+"SpaceGrotesk.ttf"))
W,H=105*mm,148*mm
CH=[("Song","#39FF88"),("Year","#FF4FD8"),("Artist","#FFE53B"),("Decade","#B85CFF"),("Era","#29B6FF")]
def cells(seed):
    r=random.Random(seed); L=[c for c in CH for _ in range(5)][:24]; r.shuffle(L); L.insert(12,None); return L
def page(c,seed,dark,label=6.5,show=True):
    bg=HexColor("#0B0B12") if dark else white; fg=white if dark else HexColor("#15151F")
    c.setFillColor(bg); c.rect(0,0,W,H,fill=1,stroke=0)
    # gradient strip top
    for i in range(60):
        t=i/59; a,b,d=(0xA2,0x38,0xFF),(0x15,0xBC,0xE6),(0x15,0xCF,0x9A)
        p,q=(a,b) if t<.5 else (b,d); u=t*2 if t<.5 else t*2-1
        col=[int(p[k]+(q[k]-p[k])*u) for k in range(3)]
        c.setFillColorRGB(*[x/255 for x in col]); c.rect(W*i/60,H-4*mm,W/60+.5,4*mm,fill=1,stroke=0)
    c.setFillColor(fg); c.setFont("Neon",26); c.drawCentredString(W/2,H-21*mm,"HITSTER")
    c.setFont("Grot",10); c.drawCentredString(W/2,H-27*mm,"B I N G O")
    m=11.5*mm; g=2.5*mm; size=(W-2*m-4*g)/5; top=H-32*mm
    for i,cell in enumerate(cells(seed)):
        x=m+(i%5)*(size+g); y=top-(i//5+1)*size-(i//5)*g
        c.saveState()
        for k in (range(7,0,-1) if cell is not None else []):
            c.setStrokeColor(HexColor('#2A2A33')); c.setStrokeAlpha(0.08); c.setLineWidth(k*1.1)
            c.roundRect(x,y,size,size,2.5*mm,fill=0,stroke=1)
        c.restoreState()
        if cell is None:
            import math
            r=2.5*mm; L=4*size-8*r+2*math.pi*r; per=L/4; seg=per/5; a=-math.pi*r/4
            c.setFillColor(bg); c.roundRect(x,y,size,size,r,fill=1,stroke=0)
            for j,(nm,hx) in enumerate(CH):
                c.saveState(); c.setLineCap(0); c.setDash([seg,per-seg],phase=(per-(a+j*seg))%per)
                c.setStrokeColor(HexColor(hx))
                for k in range(7,0,-1):
                    c.setStrokeAlpha(0.2); c.setLineWidth(k*0.55)
                    c.roundRect(x,y,size,size,r,fill=0,stroke=1)
                c.setStrokeAlpha(1); c.setLineWidth(0.9)
                c.roundRect(x,y,size,size,r,fill=0,stroke=1)
                c.restoreState()
            c.setFillColor(fg); c.setFont("Neon",11); c.drawCentredString(x+size/2,y+size/2-4,"FREE")
            continue
        n,col=cell; col=HexColor(col)
        if dark:
            c.setStrokeColor(col); c.setLineWidth(1.6); c.setFillColor(bg)
            c.roundRect(x,y,size,size,2.5*mm,fill=1,stroke=1); c.setFillColor(col)
        else:
            c.setFillColor(col); c.setStrokeColor(black); c.setLineWidth(1.2); c.roundRect(x,y,size,size,2.5*mm,fill=1,stroke=1); c.setFillColor(HexColor("#15151F"))
        c.setFont("Grot",label); c.drawCentredString(x+size/2,y+2.4*mm,n.upper())
    c.setFont("Grot",8); c.setFillColor(HexColor("#666677"))
    c.drawString(6*mm,H-10.5*mm,"Name: ______________________")
    c.drawRightString(W-6*mm,H-10.5*mm,"Sheet %02d"%seed)
    ax,ay,aw,ah=m,7*mm,W-2*m,23*mm
    c.saveState()
    for k in range(7,0,-1):
        c.setStrokeColor(HexColor('#2A2A33')); c.setStrokeAlpha(0.08); c.setLineWidth(k*1.1)
        c.roundRect(ax,ay,aw,ah,2.5*mm,fill=0,stroke=1)
    c.restoreState()
    c.setFillColor(white); c.setStrokeColor(black); c.setLineWidth(1.2)
    c.roundRect(ax,ay,aw,ah,2.5*mm,fill=1,stroke=1)
    c.setFont("Grot",label); c.setFillColor(HexColor("#888899")); c.drawString(ax+2.5*mm,ay+ah-2.5*mm-label*0.7,"ANSWER")
    if show: c.showPage()
import sys
from reportlab.lib.pagesizes import A4, landscape
def sheets(path,n,cols,rows,land,label):
    PW,PH=landscape(A4) if land else A4
    mg=6*mm; cw=(PW-2*mg)/cols; chh=(PH-2*mg)/rows; sc=min(cw/W,chh/H)
    c=canvas.Canvas(path,pagesize=(PW,PH)); seed=1
    while seed<=n:
        for r in range(rows):
            for k in range(cols):
                if seed>n: break
                x=mg+k*cw+(cw-W*sc)/2; y=PH-mg-(r+1)*chh+(chh-H*sc)/2
                c.saveState(); c.translate(x,y); c.scale(sc,sc); page(c,seed,False,label,False); c.restoreState(); seed+=1
        c.saveState(); c.setStrokeColor(HexColor("#BBBBBB")); c.setLineWidth(0.4); c.setDash([2,3])
        for k in range(1,cols): c.line(mg+k*cw,0,mg+k*cw,PH)
        for r in range(1,rows): c.line(0,mg+r*chh,PW,mg+r*chh)
        c.restoreState(); c.showPage()
    c.save(); return sc
if sys.argv[1]=="grid":
    print(sheets(sys.argv[2],int(sys.argv[3]),int(sys.argv[4]),int(sys.argv[5]),sys.argv[6]=="L",float(sys.argv[7]))); sys.exit()
c=canvas.Canvas(sys.argv[1],pagesize=(W,H))
for i in range(1,int(sys.argv[2])+1): page(c,i,False)
c.save()
