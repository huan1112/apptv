package vn.vela.tv;

/** Where the remote's cursor is. No Android types, so it can be tested on a computer. */
final class Steer {
    float x=-1,y=-1;
    /** A tap moves a little, holding the key speeds up. */
    static float step(int repeat,float unit){return repeat<=0?unit:unit*Math.min(4f,1.5f+repeat*.25f);}
    void place(float width,float height){
        if(x<0||y<0){x=width/2;y=height/2;}
        x=Math.min(x,Math.max(0,width-1));y=Math.min(y,Math.max(0,height-1));
    }
    /** Moves inside the page and returns how far the page should scroll: {across, down}. */
    float[] move(float dx,float dy,float width,float height){
        place(width,height);
        float nx=x+dx,ny=y+dy;
        x=Math.max(0,Math.min(width-1,nx));y=Math.max(0,Math.min(height-1,ny));
        return new float[]{nx-x,ny-y};
    }
}
