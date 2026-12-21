import sys
from reportlab.pdfgen import canvas
from reportlab.lib.units import mm
from reportlab.lib.colors import HexColor, white, black
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.lib.pagesizes import A4, landscape
import os
F=os.path.join(os.path.dirname(os.path.abspath(__file__)),"..","app","app","src","main","assets","fonts","")
pdfmetrics.registerFont(TTFont("Neon",F+"TiltNeon.ttf"))
pdfmetrics.registerFont(TTFont("Grot",F+"SpaceGrotesk.ttf"))
W,H=105*mm,148*mm
INK=HexColor("#15151F"); RED=HexColor("#FF3B3B"); GREY=HexColor("#666677")
PTS=[("song 2",10,"#39FF88"),("song 3",5,"#29B6FF"),("song 4",3,"#B85CFF"),("song 5",2,"#FF4FD8"),("+ hint",1,"#FFE53B")]
def glowbox(c,x,y,w,h,r,fill=white,lw=1.2):
    c.saveState()
    for k in range(7,0,-1):
        c.setStrokeColor(HexColor('#2A2A33')); c.setStrokeAlpha(0.08); c.setLineWidth(k*1.1)
        c.roundRect(x,y,w,h,r,fill=0,stroke=1)
    c.restoreState()
    c.setFillColor(fill); c.setStrokeColor(black); c.setLineWidth(lw); c.roundRect(x,y,w,h,r,fill=1,stroke=1)
def card(c,label=6.5):
    c.setFillColor(white); c.rect(0,0,W,H,fill=1,stroke=0)
    for i in range(60):
        t=i/59; a,b,d=(0xA2,0x38,0xFF),(0x15,0xBC,0xE6),(0x15,0xCF,0x9A)
        p,q=(a,b) if t<.5 else (b,d); u=t*2 if t<.5 else t*2-1
        col=[int(p[k]+(q[k]-p[k])*u) for k in range(3)]
        c.setFillColorRGB(*[x/255 for x in col]); c.rect(W*i/60,H-4*mm,W/60+.5,4*mm,fill=1,stroke=0)
    c.setFont("Grot",8); c.setFillColor(GREY)
    c.drawString(6*mm,H-10.5*mm,"Name: ______________________")
    c.setFillColor(INK); c.setFont("Neon",26); c.drawCentredString(W/2,H-21*mm,"HITSTER")
    c.setFont("Grot",10); tw=c.stringWidth("C O M M O N   T H R E A D","Grot",10)
    c.drawCentredString(W/2,H-27*mm,"C O M M O N   T H R E A D")
    # red thread under the subtitle
    c.saveState(); c.setStrokeColor(RED); c.setLineWidth(1.4); c.setLineCap(1)
    pth=c.beginPath(); x0=W/2-tw/2; y0=H-29.3*mm
    pth.moveTo(x0,y0); pth.curveTo(x0+tw*0.3,y0-1.6*mm,x0+tw*0.6,y0+1.4*mm,x0+tw,y0-0.6*mm)
    c.drawPath(pth,stroke=1,fill=0); c.restoreState()
    # score table
    m=11.5*mm; top=H-33*mm; bottom=34*mm; tw=W-2*m
    hh=10*mm; rh=(top-bottom-hh)/11
    cw_n=7*mm; cw_p=11*mm; cw_s=(tw-cw_n-cw_p)/5
    glowbox(c,m,bottom,tw,top-bottom,2.5*mm)
    # header
    hy=top-hh
    c.setFont("Grot",label); c.setFillColor(INK)
    c.drawCentredString(m+cw_n/2,hy+hh/2-2,"#")
    for j,(s,p,col) in enumerate(PTS):
        x=m+cw_n+j*cw_s
        c.setFillColor(HexColor(col)); c.setStrokeColor(black); c.setLineWidth(0.6)
        c.roundRect(x+0.8*mm,hy+0.8*mm,cw_s-1.6*mm,hh-1.6*mm,1.2*mm,fill=1,stroke=1)
        c.setFillColor(INK); c.setFont("Grot",label-0.5)
        c.drawCentredString(x+cw_s/2,hy+hh/2+0.6*mm,s)
        c.setFont("Grot",label-1.5); c.drawCentredString(x+cw_s/2,hy+hh/2-2.6*mm,"%d pt%s"%(p,"" if p==1 else "s"))
    c.setFont("Grot",label-1.5); c.drawCentredString(m+cw_n+5*cw_s+cw_p/2,hy+hh/2-2,"POINTS")
    # grid lines
    c.setStrokeColor(HexColor("#9A9AA8")); c.setLineWidth(0.5)
    for r in range(0,11):
        y=top-hh-r*rh; c.line(m,y,m+tw,y)
    xs=[m+cw_n+j*cw_s for j in range(6)]
    for x in xs: c.line(x,bottom+rh,x,top-hh)
    # row numbers
    c.setFont("Grot",label+0.5); c.setFillColor(INK)
    for r in range(10):
        y=top-hh-(r+1)*rh; c.drawCentredString(m+cw_n/2,y+rh/2-2,str(r+1))
    # total row
    ty=bottom; c.setFillColor(HexColor("#F1F1F5")); c.rect(m+0.6,ty+0.6,tw-1.2,rh-1.2,fill=1,stroke=0)
    c.setStrokeColor(black); c.setLineWidth(1.2); c.roundRect(m,bottom,tw,top-bottom,2.5*mm,fill=0,stroke=1)
    c.setLineWidth(0.9); c.line(m,ty+rh,m+tw,ty+rh)
    c.setFillColor(INK); c.setFont("Grot",label+1); c.drawRightString(xs[5]-2*mm,ty+rh/2-2.2,"TOTAL")
    c.setStrokeColor(RED); c.setLineWidth(1.2); c.roundRect(xs[5]+1*mm,ty+1*mm,cw_p-2*mm,rh-2*mm,1.2*mm,fill=0,stroke=1)
    c.setFont("Grot",label-1); c.setFillColor(GREY)
    c.drawCentredString(W/2,bottom-3.6*mm,"Cross where you locked in, write the points after the reveal")
    # answer box
    ax,ay,aw,ah=m,7*mm,W-2*m,22*mm
    glowbox(c,ax,ay,aw,ah,2.5*mm)
    c.setFont("Grot",label); c.setFillColor(HexColor("#888899")); c.drawString(ax+2.5*mm,ay+ah-2.5*mm-label*0.7,"ANSWER")
def sheets(path,n,cols,rows,land,label):
    PW,PH=landscape(A4) if land else A4
    mg=6*mm; cw=(PW-2*mg)/cols; chh=(PH-2*mg)/rows; sc=min(cw/W,chh/H)
    c=canvas.Canvas(path,pagesize=(PW,PH)); k=0
    while k<n:
        for r in range(rows):
            for q in range(cols):
                if k>=n: break
                x=mg+q*cw+(cw-W*sc)/2; y=PH-mg-(r+1)*chh+(chh-H*sc)/2
                c.saveState(); c.translate(x,y); c.scale(sc,sc); card(c,label); c.restoreState(); k+=1
        c.saveState(); c.setStrokeColor(HexColor("#BBBBBB")); c.setLineWidth(0.4); c.setDash([2,3])
        for q in range(1,cols): c.line(mg+q*cw,0,mg+q*cw,PH)
        for r in range(1,rows): c.line(0,mg+r*chh,PW,mg+r*chh)
        c.restoreState(); c.showPage()
    c.save()
sheets("CommonThread_6perA4.pdf",6,3,2,True,8.5)
sheets("CommonThread_4perA4.pdf",4,2,2,False,6.5)
c=canvas.Canvas("CommonThread_sheet.pdf",pagesize=(W,H)); card(c); c.showPage(); c.save()
