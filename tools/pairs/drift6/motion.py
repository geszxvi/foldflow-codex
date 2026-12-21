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
    # Constant downhill velocity. Ramp lateral acceleration through a clothoid-like entry.
    q=max(0.,t-.35)
    k=min(q,.70)
    x=1.11*(k**3/4.2 + .5*q*(q-k))
    vx=1.11*(.5*k*k/.70+q-k)
    heading=atan2(vx,10.3)
    slip=.324*arc((t-1.10)/1.54)-.191*arc((t-2.67)/1.44)
    return x,-10.3*t,heading+slip
def steering(t):
    return .029*sm((t-.36)/.75)-.303*arc((t-1.36)/1.32)+.135*arc((t-2.65)/1.33)
def shot(t):
    x,y,yaw=road(t)
    # Continuous camera arc in world space. Only a small off-axis approach before unfolding.
    b=.035+.155*t+.11*sm((t-.47)/1.54)+2.095*arc((t-1.12)/2.80)
    a=b-pi
    rel=b-yaw
    distance=7.15+8.70*(1.-sm((t+.66)/2.75))+.56*sm((t-2.58)/1.06)
    z=1.03+.16*sm((t-.05)/1.69)-.39*sm((t-1.6)/1.03)+.42*sm((t-2.63)/1.12)
    focal=2650.
    aim=.26+.54*cos(rel)
    cam=(x-distance*sin(a)+aim*sin(yaw),y+distance*cos(a)-aim*cos(yaw),z)
    pitch=atan2(.63-z,distance)+.112
    return x,y,yaw,cam,a,pitch,focal
def frames():
    return [1,68,113,196,250,316]+[i for i in range(2,316) if i not in (68,113,196,250)]+list(range(-2,-113,-1))
