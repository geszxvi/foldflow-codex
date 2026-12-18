"""Geometry for Crystal Christmas. World units in metres. All procedural."""
from math import sin,cos,pi,hypot,sqrt
import random, numpy as np
rng=random.Random(137)
U=rng.uniform
pick=rng.choice
# material ids: snow, wood, timber, lamp, bronze, glass, needles, crimson/gold balls, plaster, lights
faces=[]; spheres=[]; sprigs=[]; twigs=[]
def tri(a,b,c,k):
    faces.extend(((*a,k),(*b,k),(*c,k)))
def quad(a,b,c,d,k):
    tri(a,b,c,k);tri(c,d,a,k)
def cube(x,y,z,w,h,d,m):
    a=[(x+i*w*.5,y,z+j*d*.5) for i,j in [(-1,1),(1,1),(1,-1),(-1,-1)]]
    b=[(p,q+h,r) for p,q,r in a]
    quad(*a,m);quad(*b,m)
    for j in range(4):quad(a[j-1],a[j],b[j],b[j-1],m)
def orb(x,y,z,r,m=0,sy=1,sz=1):
    spheres.append((x,y,z,r,r*sy,r*sz,m))
def column(x,y,z,r,h,R,m,n=10):
    for j in range(n):
        a,b=j*2*pi/n,(j+1)*2*pi/n
        quad((x+r*sin(a),y,z+r*cos(a)),(x+r*sin(b),y,z+r*cos(b)),
             (x+R*sin(b),y+h,z+R*cos(b)),(x+R*sin(a),y+h,z+R*cos(a)),m)
def icicles(x,y,z,r):
    for i in range(2):
        l=U(.066,.24)*r
        column(x+U(-.027,.027),y-l,z,.001,l,.012*r,6,5)
def star():
    h=6.38
    for j in range(16):
        def pt(i,k,z):
            a=i*pi/8
            r=(.43 if i%4==0 else .282 if i%2==0 else .123)*k
            return r*sin(a),h+r*cos(a),z
        tri(pt(j,1,0),pt(j+1,1,0),(0,h,.14),9 if j%2 else 4)
        tri(pt(j,.81,.032),pt(j+1,.81,.032),(0,h,.16),13 if j%2 else 10)
        orb(*pt(j,1,0),.012,10)
    orb(0,h,.17,.081,11)
def pine(x,z,h,hero=False,far=False):
    column(x,-.1,z,.037*h,h if hero else h*.966,.006,2,7)
    if not hero:
        # Drooping tiered boughs, with live tips turning back up through the snow.
        local=random.Random(round((x+z)*1234))
        for layer in range(14):
            f=layer/14
            m=11
            start=h*(.12+f*.861)
            for j in range(m):
                a=(j+local.random()*.54)*pi*2/m+f*10.
                r=h*(.207-.189*f)*local.uniform(.61,1.08)
                phi=local.uniform(.035,.088)*h
                for m1 in (-1,1):
                    head=x+cos(a)*r,start-phi,z+sin(a)*r
                    mid=x+cos(a)*r*.56,start-.12*phi,z+sin(a)*r*.56
                    edge=x+cos(a+m1*.366)*r*.86,start-phi*1.12,z+sin(a+m1*.366)*r*.86
                    base=x,start+.067*h,z
                    tri(head,mid,edge,16)
                    tri(mid,base,edge,16)
                    for k in range(3):
                        w=local.uniform(.63,.99)
                        branch=x+cos(a)*r*w,start-phi*w,z+sin(a)*r*w
                        tip=x+cos(a+m1*.212)*r*(w+.13),start-phi*w-.012*h,z+sin(a+m1*.212)*r*(w+.13)
                        twigs.append((*branch,*tip,h*.015,local.uniform(0,200)))
                    if local.random()>.35:
                        p=(x+cos(a)*r*.8,start-phi*.55,z+sin(a)*r*.8)
                        orb(*p,h*.017,0,.71,1.16)
        for k in range(75):
            a=k*2.399
            y=h*(.993-.128*(k/75))
            r=h*local.uniform(.009,.028)*(1.-.6*(1.-k/75))
            twigs.append((x,y,z,x+r*cos(a),y-local.uniform(.009,.022)*h,z+r*sin(a),h*.0085,a))
        return
    layers=25
    for i in range(layers):
        u=(i+U(-.12,.12))/layers
        length=h*(.309 if hero else .203)*(1.-u)**.85
        m=int((16 if hero else 9 if not far else 7)*(1.-.56*u))
        off=i*2.399
        for j in range(m):
            a=off+2*pi*(j+U(-.23,.23))/m
            w=length*U(.79,1.055)
            y=h*(.075+.907*u)+U(-.05,.05)*w
            def pos(l,s=0):
                return (x+w*(l*cos(a)-s*sin(a)),y+(.26*(1-l)**2+.09*l**6)*w,z+w*(l*sin(a)+s*cos(a)))
            # The branch carries clusters of individually oriented needle shoots.
            K=9 if hero else (4 if not far else 2)
            for k in range(K):
                l=.17+.83*k/K
                for sign in (-1,1):
                    reach=(1.08-l)*U(.21,.5)
                    p=pos(l)
                    tip=pos(l+reach*.86,sign*reach*U(.53,1.04))
                    width=(.068+.038*w) if hero else .031*h
                    tip=(tip[0],tip[1]+U(-.10,.08)*w,tip[2])
                    def shoot(start,end,wid):
                        (sprigs if hero else twigs).append((*start,*end,wid,U(0,200)))
                    shoot(p,tip,width)
                    if hero:
                        for f in (.35,.62,.81):
                            px,py,pz=[aa+f*(bb-aa) for aa,bb in zip(p,tip)]
                            aa=a+sign*U(.59,1.39)
                            ext=width*U(1.,2.2)
                            shoot((px,py,pz),(px+ext*cos(aa),py+ext*.72,pz+ext*sin(aa)),width*.67)
                    if rng.random() < (.26 if hero else .43):
                        r=width*U(.36,.79)
                        orb(tip[0],tip[1]+width*.41,tip[2],r,0,U(.39,.73),U(.76,1.2))
                        if hero:
                            orb(tip[0]+r*.54,tip[1]+width*.38,tip[2]-.16*r,r*.79,0,.62)
            if hero:
                X,Y,Z=pos(1.)
                if rng.random()<.58:
                    rad=U(.044,.109)*(1.-.44*u)
                    orb(X,Y-.07,Z,rad,pick([7,7,8,8,12]))
                    column(X,Y-.07+rad*.89,Z,rad*.24,.026,rad*.21,4,8)
                for k in range(7):
                    l=U(.63,1.05)
                    X,Y,Z=pos(l,U(-.135,.135))
                    orb(X,Y+U(-.048,.13),Z,U(.007,.021),pick([10,10,11,13]))
    if hero:
        for i in range(1176):
            f=i/1176
            a=f*2*pi*10.4
            r=h*(.304*(1-f)**.86+.011)
            y=h*(.108+.873*f)+.072*sin(4*a)+.035*cos(7*a)
            orb(r*cos(a),y,r*sin(a),U(.008,.015),pick([10,10,11]))
        star()
def snowrow(x,y,z,w,r):
    for i in range(int(w/r)+2):
        orb(x-w*.5+i*r,y+U(-.005,.005),z,U(.88,1.26)*r,0,U(.48,.69))
def window(x,y,z,w,h):
    cube(x,y,z,w+.14,h+.14,.12,2)
    cube(x,y+.06,z+.07,w,h,.025,5)
    for i in range(3):cube(x-w*.5+i*w*.5,y+.04,z+.104,.029,h+.05,.044,2)
    for i in range(4):cube(x,y+.055+i*h/3,z+.105,w+.041,.029,.045,2)
    cube(x,y-.04,z+.13,w+.22,.094,.27,2)
    snowrow(x,y+.016,z+.226,w+.16,.059)
    for s in (-1,1):
        for j in range(4):cube(x+s*(w*.5+.074+j*.042),y,z+.035,.038,h+.12,.047,1)
def chalet(x,z,w,h,story):
    # Front wall is at z. Stacked logs, recessed frames, balcony and scalloped snow.
    d=w*1.29
    cube(x,-.3,z-d*.5,w,h+.3,d,story)
    for j in range(int(h/.142)):
        cube(x,j*.142,z+.005,w+.14,.131,.044,story)
    a=h+w*.59
    for s in (-1,1):
        tri((x-w/2,h,z),(x+w/2,h,z),(x,a,z),story)
        def roof(i,k,l):
            return x+i*s*w*.614,a-i*w*.72+l,z+.41-(d+.82)*k
        for lev,mat in [(0,2),(.095,1),(.26,0)]:
            quad(roof(0,0,lev),roof(0,1,lev),roof(1,1,lev),roof(1,0,lev),mat)
            quad(roof(0,0,lev-.12),roof(0,0,lev),roof(1,0,lev),roof(1,0,lev-.12),mat)
            quad(roof(1,0,lev-.18),roof(1,0,lev),roof(1,1,lev),roof(1,1,lev-.18),mat)
        for j in range(42):
            u=j/42
            orb(*roof(u,0,.202),U(.082,.097),0,U(.69,1.01))
            if j%2==0:orb(*roof(u,-.002,-.125),.019,10)
            if rng.random()<.42:icicles(*roof(u,.009,-.071),U(.59,1.26))
            orb(*roof(1,u,.19),.158,0,.72)
            orb(*roof(1,u,-.142),.016,10)
        for j in range(4):
            col=x+s*w*(.09+j*.12)
            cube(col,h-.05,z+.036,.073,w*(.48-j*.116),.07,2)
        for j in range(2):
            window(x+s*w*.301,.34+j*1.45,z+.049,.49,.79)
        cube(x+s*w*.488,0,z+.045,.119,h,.136,2)
        for j in range(3):
            cube(x+s*(w*.5+.022),.41,z-d*(.17+.29*j),.045,.76,.5,5)
    window(x,h+.066,z+.11,.44,.53)
    cube(x,0,z+.035,.55,1.23,.18,2)
    cube(x,.63,z+.139,.309,.39,.042,5)
    cube(x,1.37,z+.18,w,.14,.56,2)
    cube(x,1.84,z+.425,w,.056,.06,2)
    for i in range(31):
        cube(x-w*.5+i*w/30,1.4,z+.425,.03,.44,.03,2)
        orb(x-w*.5+i*w/30,1.803-.094*sin(i*pi/10)**2,z+.5,.017,10)
    snowrow(x,1.9,z+.43,w,.058)
    cube(x+(1 if x>0 else -1)*w*.31,h,z-.96,.39,w*.673,.48,1)
    cube(x+(1 if x>0 else -1)*w*.31,h+w*.673,z-.96,.497,.126,.59,0)
def lamp(x,z):
    column(x,0,z,.087,1.81,.035,3)
    column(x,.16,z,.116,.34,.087,3)
    for y,r in [(.07,.16),(.23,.097),(1.54,.073),(1.68,.083),(1.77,.165),(2.19,.224)]:
        column(x,y,z,r,.07,r*.9,4)
    column(x,1.84,z,.113,.351,.15,5,6)
    column(x,1.841,z,.062,.27,.046,10,6)
    for j in range(6):
        a=j*pi/3
        column(x+.152*sin(a),1.83,z+.152*cos(a),.019,.41,.018,3,5)
    column(x,2.25,z,.245,.18,.039,0,6)
    orb(x,2.45,z,.057,4)
    orb(x,0,z,.33,0,.6)
def spire(x,z):
    y=4.98
    cube(x,-.2,z,1.65,y+.3,1.65,14)
    for k in range(3):
        cube(x,y+k*.19,z,2.-k*.19,.11,1.96-k*.19,0)
    for side in (-1,1):
        for i in range(3):window(x+side*.4,1.08+i*1.3,z+.827,.227,.7)
    cube(x,y+.44,z,1.37,1.33,1.37,2)
    cube(x,y+1.67,z,1.77,.093,1.77,0)
    for j in range(8):
        a=(j+.5)*pi/4;b=(j+1.5)*pi/4
        tri((x+1.13*sin(a),y+1.68,z+1.13*cos(a)),(x,y+4.18,z),(x+1.13*sin(b),y+1.68,z+1.13*cos(b)),0 if j%2 else 3)
    column(x,y+3.99,z,.015,.71,.011,4)
    orb(x,y+4.37,z,.091,10)
    orb(x,y+1.09,z+.69,.49,5,1,.072)
    for i in range(12):
        a=i*pi/6
        orb(x+.41*sin(a),y+1.09+.41*cos(a),z+.737,.031,2)
    cube(x-.133,y+1.076,z+.746,.29,.035,.02,3)
    cube(x,y+1.09,z+.746,.032,.36,.02,3)
def build():
    pine(0.,0.,6.05,True)
    spire(-3.99,-7.2)
    for s in (-1,1):
        chalet(s*3.94,-1.62 if s>0 else -2.35,3.54,2.78 if s>0 else 2.64,1)
        chalet(s*7.68,-.46,3.5,2.73,2)
        chalet(s*1.69,-6.8,2.92,2.48,2)
        for j in range(3):
            lamp(s*(2.18+j*.51),2.72-j*2.08)
        for i in range(24):
            z=2.65+.138*i
            x=s*(2.19+.022*i)
            cube(x,0,z,.096,.76,.105,2)
            orb(x,.76,z,.081,0,.86)
        for y in (.38,.61):
            cube(s*2.445,y,4.27,.079,.078,3.4,1)
        for k in range(6):
            pine(s*U(3.21,4.9),U(-1.3,1.34),U(1.59,3.16))
        for k in range(2):
            pine(s*(3.92+.83*k),3.+.54*k,4.86+1.09*k)
        for k in range(10):
            pine(s*U(1.85,13.),U(-12.,-7.),U(3.9,8.52),far=True)
    for i in range(69):
        pine(U(-24.,24.),U(-23.,-13.),U(4.6,11.93),far=True)
    # Sculpted ground snow, with soft banks and a narrow path through the square.
    rows=[]
    for i in range(163):
        x=-5.+10.*i/162
        row=[]
        for j in range(182):
            z=-3.+.064*j
            v=sin(4.5*x+sin(7.*z))*.016+cos(6.6*z+.67*x)*.019+.013*sin(9.*x-13.*z)
            r=hypot(x,z)
            h=.042+(1.+sin(z*2.7)*.11)*(.245+.091*sin(2.*x+z)+v)*(.5+.5*np.tanh((abs(x)-1.51-.133*sin(z*2.1))*4.3))+.143*np.exp(-((r-1.144)/.55)**2)+v*.16
            row.append((x,h,z))
            if i*j:quad(rows[-1][j-1],rows[-1][j],row[j],row[j-1],15)
        rows.append(row)
    for i in range(820):
        x=pick([-1,1])*U(1.68,6.6)
        orb(x,-.08,U(-1.83,6.4),U(.16,.71),0,U(.19,.35))
    quad((-60.,0,16.),(60.,0,16.),(60.,0,-49.),(-60.,0,-49.),15)
