package com.george.w27wall;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/** Two rigid leaves, in mm. Both interior display halves meet at x=z=0. */
final class FoldMesh {
    static final float HALF=71.6f, HEIGHT=158.4f, DEPTH=4.1f;
    static final float DISPLAY_H=155.2f, DISPLAY_W=DISPLAY_H*2256/2504;
    static final float OUTER_W=DISPLAY_H*1080/2520;
    static final int STRIDE=9;
    static final int METAL=0, BLACK=1, GLASS=2, KEY=3, BAND=4;
    final FloatBuffer data;
    final int count;
    int firstVertex;

    private FoldMesh(Builder b){
        count=b.size/STRIDE;
        data=ByteBuffer.allocateDirect(b.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        data.put(b.values,0,b.size).position(0);
    }

    static FoldMesh body(boolean moving){
        Builder b=new Builder();
        float x=moving?-HALF:0;
        // Flat hinge side, rounded free edge and rolled chamfers on both faces.
        b.solid(x,-HEIGHT/2,HALF,HEIGHT,-DEPTH+.06f,-.06f,
                moving?5.4f:.34f,moving?.34f:5.4f,.42f,METAL);
        b.face(moving?x+.63f:x,-HEIGHT/2+.63f,HALF-.63f,HEIGHT-1.26f,-.035f,
                moving?4.8f:0,moving?0:4.8f,BLACK,false);
        if(moving){
            b.face(-HALF+.65f,-HEIGHT/2+.65f,HALF-1.3f,HEIGHT-1.3f,-DEPTH+.03f,
                    4.8f,1.9f,BLACK,true);
            b.face(-HALF/2-5,HEIGHT/2-1.3f,10,.5f,-DEPTH,
                    .25f,.25f,BAND,true);
        }else{
            // The rocker and fingerprint key sit in the rail of the stationary half.
            b.solid(HALF-.2f,23, .62f,16,-3.1f,-1.05f,.3f,.3f,.16f,KEY);
            b.solid(HALF-.18f,4,.46f,10,-3.25f,-.95f,.2f,.2f,.12f,KEY);
        }
        for(float y:new float[]{-63,62}){
            b.solid(moving?-HALF-.012f:HALF-.05f,y,.062f,.68f,-DEPTH+.42f,-.42f,0,0,0,BAND);
        }
        return new FoldMesh(b);
    }

    static FoldMesh screen(boolean moving,boolean cover){
        Builder b=new Builder();
        if(cover){
            b.face(-HALF/2-OUTER_W/2,-DISPLAY_H/2,OUTER_W,DISPLAY_H,-DEPTH,
                    4.15f,1.9f,GLASS,true);
        }else{
            b.face(moving?-DISPLAY_W/2:0,-DISPLAY_H/2,DISPLAY_W/2,DISPLAY_H,0,
                    moving?4:0,moving?0:4,GLASS,false);
        }
        return new FoldMesh(b);
    }

    private static final class Builder {
        float[] values=new float[8192];
        int size;
        void vertex(float[] v,int kind){
            if(size+STRIDE>values.length)values=java.util.Arrays.copyOf(values,values.length*2);
            System.arraycopy(v,0,values,size,8);
            values[size+8]=kind;
            size+=STRIDE;
        }
        void triangle(float[] a,float[] b,float[] c,int kind){
            vertex(a,kind);vertex(b,kind);vertex(c,kind);
        }

        // Stable vertex correspondence across concentric rings, even at square corners.
        float[][] ring(float x,float y,float w,float h,float z,float l,float r,
                       float inset,float az,boolean reverse){
            int steps=12;
            float[][] out=new float[4*(steps+1)][];
            int i=0;
            for(int corner=0;corner<4;corner++){
                boolean right=corner==0||corner==3;
                boolean upper=corner<2;
                float radius=Math.max(0,(right?r:l)-inset);
                float cx=right?x+w-inset-radius:x+inset+radius;
                float cy=upper?y+h-inset-radius:y+inset+radius;
                for(int s=0;s<=steps;s++){
                    double a=(corner+s/(double)steps)*Math.PI*.5;
                    float nx=(float)Math.cos(a),ny=(float)Math.sin(a);
                    float px=cx+radius*nx,py=cy+radius*ny;
                    float radial=(float)Math.sqrt(Math.max(0,1-az*az));
                    float u=reverse?(.5f-(px+HALF/2)/OUTER_W):(.5f+px/DISPLAY_W);
                    out[i++]=new float[]{px,py,z,nx*radial,ny*radial,az,u,.5f-py/DISPLAY_H};
                }
            }
            return out;
        }
        void face(float x,float y,float w,float h,float z,float l,float r,int kind,boolean reverse){
            float[][] ring=ring(x,y,w,h,z,l,r,0,reverse?-1:1,reverse);
            cap(ring,kind);
        }
        void cap(float[][] v,int kind){
            for(int i=1;i<v.length-1;i++)triangle(v[0],v[i],v[i+1],kind);
        }
        void solid(float x,float y,float w,float h,float back,float front,
                   float l,float r,float bevel,int kind){
            float[][] previous=null;
            float[] normals={-1,-.7071f,0,0,.7071f,1};
            for(int i=0;i<normals.length;i++){
                float az=normals[i];
                float z=i<3?back+bevel*(1+az):front-bevel*(1-az);
                float inset=bevel*(1-(float)Math.sqrt(Math.max(0,1-az*az)));
                float[][] next=ring(x,y,w,h,z,l,r,inset,az,false);
                if(previous==null)cap(next,kind);
                else for(int j=0;j<next.length;j++){
                    int k=(j+1)%next.length;
                    triangle(previous[j],previous[k],next[j],kind);
                    triangle(previous[k],next[k],next[j],kind);
                }
                previous=next;
            }
            cap(previous,kind);
        }
    }
}
