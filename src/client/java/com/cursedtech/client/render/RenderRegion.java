package com.cursedtech.client.render;

/** Conservative pixel bounds of camera-relative boxes projected by a column-major matrix. */
public final class RenderRegion {
    public record Rect(int x,int y,int width,int height) {
        public boolean empty(){return width<=0||height<=0;}
        public static Rect full(int w,int h){return new Rect(0,0,w,h);}
        public Rect intersect(Rect other) {
            int left=Math.max(x,other.x), bottom=Math.max(y,other.y);
            int right=Math.min(x+width,other.x+other.width), top=Math.min(y+height,other.y+other.height);
            return new Rect(left,bottom,Math.max(0,right-left),Math.max(0,top-bottom));
        }
        /** Project integer coverage to another target's pixel grid without changing the UV mapping. */
        public Rect scale(int fromW,int fromH,int toW,int toH,int padX,int padY) {
            if(empty())return this;
            int left=Math.max(0,(int)((long)x*toW/fromW)-padX);
            int bottom=Math.max(0,(int)((long)y*toH/fromH)-padY);
            int right=(int)Math.min(toW,((long)(x+width)*toW+fromW-1)/fromW+padX);
            int top=(int)Math.min(toH,((long)(y+height)*toH+fromH-1)/fromH+padY);
            return new Rect(left,bottom,right-left,top-bottom);
        }
    }
    private final float[] matrix;
    private double minX=1,minY=1,maxX=-1,maxY=-1;
    private boolean full;
    public RenderRegion(float[] matrix){this.matrix=matrix;}
    public void clear(){
        minX=minY=1;
        maxX=maxY=-1;
        full=false;
    }
    public boolean isFull(){return full;}
    public void add(float x,float y,float z,float rx,float ry,float rz){
        add(matrix,x,y,z,rx,ry,rz);
    }
    /** Union coordinates from different producers with their own model/view transforms. */
    public void add(float[] clip,double x,double y,double z,double rx,double ry,double rz){
        if(full)return;
        double left=Double.POSITIVE_INFINITY,bottom=left,right=Double.NEGATIVE_INFINITY,top=right;
        int behind=0;
        for(int i=0;i<8;i++){
            double px=x+((i&1)==0?-rx:rx),py=y+((i&2)==0?-ry:ry),pz=z+((i&4)==0?-rz:rz);
            double w=clip[3]*px+clip[7]*py+clip[11]*pz+clip[15];
            if(!Double.isFinite(w)){full=true;return;}
            if(w<=.001){behind++;continue;}
            double sx=(clip[0]*px+clip[4]*py+clip[8]*pz+clip[12])/w;
            double sy=(clip[1]*px+clip[5]*py+clip[9]*pz+clip[13])/w;
            if(!Double.isFinite(sx)||!Double.isFinite(sy)){full=true;return;}
            left=Math.min(left,sx);right=Math.max(right,sx);
            bottom=Math.min(bottom,sy);top=Math.max(top,sy);
        }
        if(behind==8)return;
        if(behind!=0){full=true;return;}
        if(right< -1||left>1||top< -1||bottom>1)return;
        minX=Math.min(minX,left);maxX=Math.max(maxX,right);
        minY=Math.min(minY,bottom);maxY=Math.max(maxY,top);
    }
    public Rect pixels(int w,int h){
        if(full)return Rect.full(w,h);
        if(minX>maxX||minY>maxY)return new Rect(0,0,0,0);
        int x0=Math.max(0,(int)Math.floor((Math.max(-1,minX)*.5+.5)*w)-2);
        int y0=Math.max(0,(int)Math.floor((Math.max(-1,minY)*.5+.5)*h)-2);
        int x1=Math.min(w,(int)Math.ceil((Math.min(1,maxX)*.5+.5)*w)+2);
        int y1=Math.min(h,(int)Math.ceil((Math.min(1,maxY)*.5+.5)*h)+2);
        return new Rect(x0,y0,Math.max(0,x1-x0),Math.max(0,y1-y0));
    }
}
