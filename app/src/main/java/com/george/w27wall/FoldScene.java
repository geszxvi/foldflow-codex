package com.george.w27wall;

import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.opengl.GLES11Ext;
import android.opengl.GLUtils;
import android.os.Handler;
import android.view.Surface;
import static android.opengl.GLES20.*;

/** Owned exclusively by the preview EGL thread. No per-frame CPU copies of video. */
final class FoldScene {
    private static final String VERT = """
        uniform vec2 projection;
        uniform vec2 rot;
        uniform float centre;
        attribute vec3 position;
        attribute vec3 normal;
        attribute vec2 coord;
        attribute float material;
        varying vec3 n;
        varying vec2 uv;
        varying float kind;
        varying vec3 world;
        vec3 turn(vec3 p) {
            return vec3(rot.x*p.x+rot.y*p.z,p.y,rot.x*p.z-rot.y*p.x);
        }
        void main(){
            n=turn(normal);
            world=turn(position);
            uv=coord;
            kind=material;
            gl_Position=vec4((world.x-centre)*projection.x,world.y*projection.y,-world.z/96.0,1.0);
        }
        """;
    private static final String FRAG = """
        #extension GL_OES_EGL_image_external : require
        precision highp float;
        varying vec3 n;
        varying vec2 uv;
        varying float kind;
        varying vec3 world;
        uniform samplerExternalOES movie;
        uniform sampler2D still;
        uniform sampler2D overlay;
        uniform mat4 texMatrix;
        uniform vec4 crop;
        uniform vec3 a0,a1,a2;
        uniform float video;
        uniform vec2 mm;
        uniform vec2 lens;
        uniform float light;
        vec3 adjustImage(vec3 c){
            c *= exp2(a0.x*.9);
            c=(c-.5)*(1.+a0.y*(a0.y > 0.0 ? 0.8 : 0.6))+.5;
            vec3 weights=vec3(.2126,.7152,.0722);
            float l=dot(c,weights);
            c+=a0.z*.32*smoothstep(.45,1.,l);
            c+=a1.x*.32*(1.-smoothstep(0.,.55,l));
            l=dot(c,weights);
            c=mix(vec3(l),c,1.+a1.y);
            float cs=max(c.r,max(c.g,c.b))-min(c.r,min(c.g,c.b));
            c=mix(vec3(l),c,1.+a1.z*(1.-clamp(cs,0.,1.))*1.3);
            c+=vec3(.09,.02,-.09)*a2.x+vec3(.05,-.07,.05)*a2.y;
            float v=smoothstep(.3,.95,length((uv-.5)*1.35));
            return clamp(c*(1.-a2.z*v*(a2.z > 0.0 ? 0.75 : 0.35)),0.,1.);
        }
        void main(){
            vec3 N=normalize(n);
            float facing=clamp(N.z,0.,1.);
            vec3 reflected=reflect(vec3(0.,0.,-1.),N);
            vec3 key=normalize(vec3(-.6,.65,.56)-world*.004);
            float strip=pow(max(0.,dot(reflected,key)),16.);
            float rim=pow(1.-abs(N.z),3.);
            vec3 color;
            if(kind>1.5 && kind<2.5){
                vec2 q=mix(crop.xy,crop.zw,uv);
                vec3 rgb;
                if(video>.5){
                    vec2 st=(texMatrix*vec4(q.x,1.-q.y,0.,1.)).xy;
                    rgb=texture2D(movie,st).rgb;
                }else rgb=texture2D(still,q).rgb;
                vec4 ui=texture2D(overlay,uv);
                #ifdef ADJUST_TONE
                rgb=adjustImage(rgb);
                #endif
                color=rgb*(1.-ui.a)+ui.rgb;
                float d=length((uv-lens)*mm);
                color=mix(vec3(.012,.017,.024),color,smoothstep(1.34,1.57,d));
                color+=vec3(.08,.095,.135)*smoothstep(1.,1.26,d)*(1.-smoothstep(1.27,1.54,d));
                color*=light*(.15+.85*smoothstep(.025,.85,facing));
                color+=vec3(.72,.83,1.)*(strip*.07+rim*.032);
            }else if(kind<.5 || (kind>2.5 && kind<3.5)){
                float sheen=.35+.65*max(dot(N,key),0.);
                float white=pow(max(0.,dot(reflected,normalize(vec3(.7,.1,.78)))),25.);
                vec3 tint=kind>2.5?vec3(.18,.20,.23):vec3(.28,.306,.34);
                color=tint*sheen+vec3(.47*strip+.28*white+.055*rim);
            }else color=kind>3.5?vec3(.075,.08,.09):vec3(.018,.021,.028);
            gl_FragColor=vec4(color,1.);
        }
        """;

    static final int EXTERNAL=GLES11Ext.GL_TEXTURE_EXTERNAL_OES;
    final class Feed {
        final int video=texture(EXTERNAL), still=texture(GL_TEXTURE_2D), overlay=texture(GL_TEXTURE_2D);
        final SurfaceTexture input=new SurfaceTexture(video);
        final Surface output=new Surface(input);
        final float[] matrix=new float[16];
        float[] crop={0,0,1,1};
        boolean pending, live;
        Feed(Handler handler,Runnable redraw){
            input.setOnFrameAvailableListener(st->{pending=true;redraw.run();},handler);
        }
        void upload(Bitmap image,Bitmap status,float[] area){
            crop=area;
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D,still);
            if(image!=null)GLUtils.texImage2D(GL_TEXTURE_2D,0,image,0);
            else glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,1,1,0,GL_RGBA,GL_UNSIGNED_BYTE,null);
            glActiveTexture(GL_TEXTURE2);
            glBindTexture(GL_TEXTURE_2D,overlay);
            GLUtils.texImage2D(GL_TEXTURE_2D,0,status,0);
        }
        void bind(boolean outside){
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(EXTERNAL,video);
            if(pending){
                input.updateTexImage();
                input.getTransformMatrix(matrix);
                pending=false;live=true;
            }
            glActiveTexture(GL_TEXTURE1);glBindTexture(GL_TEXTURE_2D,still);
            glActiveTexture(GL_TEXTURE2);glBindTexture(GL_TEXTURE_2D,overlay);
            glUniformMatrix4fv(texMatrix,1,false,matrix,0);
            glUniform1f(isMovie,live?1:0);
            glUniform4fv(area,1,crop,0);
            glUniform2f(size,outside?FoldMesh.OUTER_W:FoldMesh.DISPLAY_W,FoldMesh.DISPLAY_H);
            glUniform2f(lens,outside?.5f:.745f,.022f);
        }
        void release(){
            input.setOnFrameAvailableListener(null);
            output.release();input.release();
        }
    }

    private final FoldMesh base=FoldMesh.body(false), lid=FoldMesh.body(true),
            outside=FoldMesh.screen(true,true), left=FoldMesh.screen(true,false),
            right=FoldMesh.screen(false,false);
    private final int program=glCreateProgram();
    private final int[] geometry=new int[1];
    private final int rotation,centre,texMatrix,isMovie,area,size,lens,light,projection;
    final Feed cover,inner;
    FoldScene(Handler handler,Runnable redraw,float[] adjustments){
        compile(GL_VERTEX_SHADER,VERT);
        compile(GL_FRAGMENT_SHADER,Store.adjusted(adjustments)?"#define ADJUST_TONE 1\n"+FRAG:FRAG);
        glBindAttribLocation(program,0,"position");glBindAttribLocation(program,1,"normal");
        glBindAttribLocation(program,2,"coord");glBindAttribLocation(program,3,"material");
        glLinkProgram(program);
        int[] ok=new int[1];
        glGetProgramiv(program,GL_LINK_STATUS,ok,0);
        if(ok[0]==0)throw new IllegalStateException(glGetProgramInfoLog(program));
        glUseProgram(program);
        rotation=loc("rot");centre=loc("centre");texMatrix=loc("texMatrix");
        isMovie=loc("video");area=loc("crop");size=loc("mm");lens=loc("lens");
        projection=loc("projection");light=loc("light");
        glUniform1i(loc("movie"),0);glUniform1i(loc("still"),1);glUniform1i(loc("overlay"),2);
        for(int i=0;i<3;i++)glUniform3fv(loc("a"+i),1,adjustments,3*i);
        uploadGeometry(base,lid,outside,left,right);
        glEnable(GL_DEPTH_TEST);
        glDepthFunc(GL_LEQUAL);
        glClearColor(0,0,0,1);
        cover=new Feed(handler,redraw);inner=new Feed(handler,redraw);
    }
    private int loc(String name){return glGetUniformLocation(program,name);}
    private void compile(int type,String source){
        int shader=glCreateShader(type);
        glShaderSource(shader,source);
        glCompileShader(shader);
        int[] ok=new int[1];
        glGetShaderiv(shader,GL_COMPILE_STATUS,ok,0);
        if(ok[0]==0)throw new IllegalStateException(glGetShaderInfoLog(shader));
        glAttachShader(program,shader);
        glDeleteShader(shader);
    }
    private static int texture(int target){
        int[] id=new int[1];glGenTextures(1,id,0);
        glBindTexture(target,id[0]);
        glTexParameteri(target,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(target,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(target,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(target,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        return id[0];
    }
    // The hinge angle changes, but the rigid meshes do not. Keep one interleaved VBO
    // and one attribute layout bound for the lifetime of this private EGL context.
    private void uploadGeometry(FoldMesh... parts){
        int stride=FoldMesh.STRIDE*4,vertices=0;
        for(FoldMesh mesh:parts){
            mesh.firstVertex=vertices;
            vertices+=mesh.count;
        }
        glGenBuffers(1,geometry,0);
        glBindBuffer(GL_ARRAY_BUFFER,geometry[0]);
        glBufferData(GL_ARRAY_BUFFER,vertices*stride,null,GL_STATIC_DRAW);
        for(FoldMesh mesh:parts){
            mesh.data.position(0);
            glBufferSubData(GL_ARRAY_BUFFER,mesh.firstVertex*stride,mesh.count*stride,mesh.data);
        }
        for(int i=0;i<4;i++)glEnableVertexAttribArray(i);
        glVertexAttribPointer(0,3,GL_FLOAT,false,stride,0);
        glVertexAttribPointer(1,3,GL_FLOAT,false,stride,12);
        glVertexAttribPointer(2,2,GL_FLOAT,false,stride,24);
        glVertexAttribPointer(3,1,GL_FLOAT,false,stride,32);
    }
    private void draw(FoldMesh mesh){
        glDrawArrays(GL_TRIANGLES,mesh.firstVertex,mesh.count);
    }

    void render(int w,int h,int inset,float open){
        glViewport(0,0,w,h);
        glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
        // Fixed orthographic scale. Only the leaves turn, about the same physical axis.
        float scale=Math.min(w/(2*FoldMesh.HALF+1.5f),(h-2f*inset)/FoldMesh.HEIGHT);
        glUniform2f(projection,2*scale/w,2*scale/h);
        double yaw=-.16*Math.sin(open*Math.PI);
        double turn=yaw+Math.PI*(1-open);
        float c=(float)Math.cos(turn),s=(float)Math.sin(turn);
        float rc=(float)Math.cos(yaw),rs=(float)Math.sin(yaw);
        // A hard max(0,cos) snapped the camera velocity as the edge crossed the hinge.
        // Blend the projected silhouette through that point, preserving both endpoints.
        float extent=.5f*(c+(float)Math.sqrt(c*c+.04f*s*s));
        float minX=-FoldMesh.HALF*extent-FoldMesh.DEPTH*s;
        float maxX=FoldMesh.HALF*rc-FoldMesh.DEPTH*rs;
        glUniform1f(centre,(minX+maxX)*.5f);
        // Near leaf first, so depth testing can skip covered wallpaper fragments.
        boolean front=c<=0;
        if(front)cover.bind(true);
        else inner.bind(false);
        glUniform2f(rotation,c,s);
        float brightness=.1f+.9f*Math.min(1,Math.max(0,(open-.17f)/.72f));
        glUniform1f(light,front?1:brightness);
        draw(front?outside:left);
        draw(lid);
        if(front)inner.bind(false);
        glUniform2f(rotation,rc,rs);
        glUniform1f(light,brightness);
        draw(right);
        draw(base);
        if(glGetError()!=GL_NO_ERROR)throw new IllegalStateException("Fold render");
    }
    void release(){
        cover.release();inner.release();
        glDeleteBuffers(1,geometry,0);
        glDeleteProgram(program);
    }
}
