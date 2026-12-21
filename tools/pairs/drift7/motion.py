from math import *
def sat(f):return min(1.,max(0.,f))
def sm(f):
    x=sat(f)
    return x*x*(3-2*x)
def coast(f,start,dur):
    u=sat((f-start)/dur)
    return min(f,start+dur)-dur*(u**3-.5*u**4)
def clock(i):
    # exactly one world time at the crossover, rolling straight through on phone
    return (coast(-i-1,60,52) if i<0 else coast(i-1,241,74)*86/112)/60
def arc(u):
    v=sat(u)
    return v*v*v*(10.-15.*v+6.*v*v)
def road(t):
    q=max(0.,t-.35)
    k=min(q,.70)
    x=1.38*(k**3/4.2 + .5*q*(q-k))
    vx=1.38*(.5*k*k/.70+q-k)
    brake=max(t-1.,0.)
    gas=max(t-2.45,0.)
    heading=atan2(vx,10.3-1.10*brake+1.50*gas)
    slip=.295*arc((t-1.06)/1.44)-.264*arc((t-2.39)/1.53)
    return x,-10.3*t+.55*brake**2-.75*gas**2,heading+slip
def steering(t):
    return .038*sm((t-.36)/.72)-.304*arc((t-1.23)/1.16)+.243*arc((t-2.38)/1.31)
def shot(t):
    x,y,yaw=road(t)
    # Lateral dolly on the outside of the bend. The car overtakes it.
    def ramp(v,d):
        k=min(max(v,0),d)
        return k**3/d**2*(1-.5*k/d)+max(v-d,0)
    L=10.65-2.27*t-5.77*ramp(t-1.08,1.30)+4.98*ramp(t-2.85,1.01)
    R=.48+.94*t+4.40*ramp(t-.63,1.23)-10.34*ramp(t-1.85,1.27)
    aim=.85-.69*sm((t-1.86)/1.18)-.12*sm((t-3.13)/.48)
    cam=(x+R+aim*sin(yaw),y-L-aim*cos(yaw),.88+.12*sm(t/3.6))
    pitch=atan2(.63-cam[2],hypot(L,R))+.081
    return x,y,yaw,cam,atan2(R,L)-pi,pitch,2650.
