package vn.vela.tv;
import java.nio.charset.StandardCharsets;
// QR version 3, byte mode, error correction L, mask 0.
final class Qr {
    static final int N=29;
    final boolean[][] dark=new boolean[N][N],fixed=new boolean[N][N];
    void put(int x,int y,boolean v){
        if(x>=0&&y>=0&&x<N&&y<N){dark[y][x]=v;fixed[y][x]=true;}
    }
    void finder(int x,int y){
        for(int j=-4;j<=4;j++)for(int i=-4;i<=4;i++){
            int r=Math.max(Math.abs(i),Math.abs(j));put(x+i,y+j,r!=2&&r!=4);
        }
    }
    static int mul(int a,int b){
        int value=0;for(int i=7;i>=0;i--){value=(value<<1)^((value>>>7)*285);if(((b>>>i)&1)!=0)value^=a;}return value;
    }
    Qr(String url){
        byte[] bytes=url.getBytes(StandardCharsets.US_ASCII);
        if(bytes.length>53)throw new IllegalArgumentException();
        int[] words=new int[70];words[0]=64|(bytes.length>>4);words[1]=(bytes.length&15)<<4;
        for(int i=0;i<bytes.length;i++){int c=bytes[i]&255;words[i+1]|=c>>4;words[i+2]=(c&15)<<4;}
        for(int i=bytes.length+2;i<55;i++)words[i]=((i-bytes.length)%2==0)?236:17;
        int[] gen=new int[16];gen[0]=1;
        int root=1;for(int i=0;i<15;i++){for(int j=i+1;j>0;j--)gen[j]^=mul(gen[j-1],root);root=mul(root,2);}
        int[] rem=words.clone();
        for(int i=0;i<55;i++){int v=rem[i];for(int j=0;j<=15;j++)rem[i+j]^=mul(v,gen[j]);}
        System.arraycopy(rem,55,words,55,15);
        for(int i=0;i<N;i++){put(6,i,(i&1)==0);put(i,6,(i&1)==0);}
        finder(3,3);finder(N-4,3);finder(3,N-4);
        for(int j=-2;j<=2;j++)for(int i=-2;i<=2;i++)put(22+i,22+j,Math.max(Math.abs(i),Math.abs(j))!=1);
        for(int i=0;i<15;i++){
            boolean v=((0x77c4>>i)&1)!=0;
            if(i<8)put(8,i<6?i:i==6?7:8,v);else put(i==8?7:14-i,8,v);
            if(i<8)put(N-1-i,8,v);else put(8,N-15+i,v);
        }
        put(8,N-8,true);
        int bit=0;boolean up=true;
        for(int x=N-1;x>0;x-=2){
            if(x==6)x--;
            for(int t=0;t<N;t++)for(int k=x;k>=x-1;k--){
                int y=up?N-1-t:t;if(fixed[y][k])continue;
                boolean value=bit<560&&((words[bit>>3]>>(7-(bit&7)))&1)!=0;
                dark[y][k]=value^(((k+y)&1)==0);bit++;
            }
            up=!up;
        }
    }
}
