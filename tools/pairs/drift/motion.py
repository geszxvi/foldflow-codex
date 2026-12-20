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
def shot(t):
    # constant-speed approach blending into a left-to-right powerslide
    slide=sm((t-1.10)/1.20)
    yaw=.065*sin(3.3*t-1.3)+.66*slide-.27*sm((t-2.46)/1.26)
    x=.34*sin(t*2.7)+2.0*sm((t-1.43)/2.45)
    y=-10.3*t
    a=-.55+.615*sm((t+.25)/1.74)-.585*sm((t-1.23)/2.08)
    distance=10.4-3.64*sm(t/1.53)-.49*sm((t-1.31)/1.10)+.49*sm((t-2.33)/1.25)
    z=2.1-1.34*sm(t/1.2)+.32*sm((t-1.35)/1.4)-.34*sm((t-2.8)/1.)
    focal=2570.
    cam=(x-distance*sin(a),y+distance*cos(a),z)
    pitch=atan2(.63-z,distance)+.112
    return x,y,yaw,cam,a,pitch,focal
def frames():
    return [1,68,113,196,250,316]+[i for i in range(2,316) if i not in (68,113,196,250)]+list(range(-2,-113,-1))
