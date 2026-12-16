"""Collection 12: independent procedural scenes, all positions in half-display heights."""
import moderngl as gl
def scene(ctx,name,source,vs):
    if name=='cymatics_v1':
        prog=ctx.program(vertex_shader=source('cymatics.vert'),fragment_shader=source('cymatics.frag'))
        grains=ctx.vertex_array(prog,[])
        def draw():
            ctx.disable(gl.DEPTH_TEST)
            ctx.enable(gl.PROGRAM_POINT_SIZE|gl.BLEND)
            ctx.blend_func=gl.ONE,gl.ONE
            grains.render(mode=gl.POINTS,vertices=1100000)
            ctx.disable(gl.BLEND|gl.PROGRAM_POINT_SIZE)
        return prog,False,draw
    if name=='moire_v1':
        prog=ctx.program(vertex_shader=vs,fragment_shader=source('moire.frag'))
        lines=ctx.vertex_array(prog,[])
        return prog,False,lambda:lines.render(vertices=3)
    return velvet(ctx,source,vs)

def velvet(ctx,source,vs):
    pile=source('pile.glsl')
    floor=ctx.program(vertex_shader=vs,fragment_shader='#version 430\n'+pile+"""
out vec4 color;
void main(){
    vec2 p=(gl_FragCoord.xy-.5*size)/1260.;
    color=vec4(cloth(p).rgb*.74,1.);
}""")
    mat=ctx.vertex_array(floor,[])
    prog=ctx.program(vertex_shader='#version 430\n'+pile+source('velvet.vert'),fragment_shader="""#version 430
in vec3 dye;
out vec4 color;
void main(){color=vec4(dye,1.);}
""")
    hair=ctx.vertex_array(prog,[])
    def draw():
        for key in ('grow','unfold','size'): floor[key].value=prog[key].value
        ctx.disable(gl.DEPTH_TEST)
        mat.render(vertices=3)
        ctx.enable(gl.DEPTH_TEST)
        hair.render(mode=gl.LINES,vertices=4,instances=820000)
    return prog,True,draw
