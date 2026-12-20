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
    # Traverse the front quarter, linger briefly at wheel height, then arc behind.
    a=-3.21+.53*sm((t-.05)/1.57)+2.12*sm((t-1.28)/2.12)
    distance=14.2-5.77*sm((t+.14)/1.53)-2.08*sm((t-1.34)/.88)+.62*sm((t-2.24)/1.16)
    z=1.27-.42*sm(t/.68)+.34*sm((t-.58)/1.06)-.50*sm((t-1.52)/.71)+.52*sm((t-2.29)/1.14)
    focal=2650.
    aim=.26+.84*sm((t-.55)/.85)*(1-sm((t-1.5)/.83))-.28*sm((t-2.47)/.84)
    cam=(x-distance*sin(a)+aim*sin(yaw),y+distance*cos(a)-aim*cos(yaw),z)
    pitch=atan2(.63-z,distance)+.112
    return x,y,yaw,cam,a,pitch,focal
def frames():
    return [1,68,113,196,250,316]+[i for i in range(2,316) if i not in (68,113,196,250)]+list(range(-2,-113,-1))
