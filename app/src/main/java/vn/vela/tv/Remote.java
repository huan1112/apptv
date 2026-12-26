package vn.vela.tv;
import android.app.*;
import android.view.KeyEvent;
import java.lang.ref.WeakReference;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

final class Remote {
    static WeakReference<Activity> top=new WeakReference<>(null);
    static void enter(Activity a){top=new WeakReference<>(a);}
    static void leave(Activity a){if(top.get()==a)top.clear();}
    static final String HTML="<meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>Vela Remote</title>"+
        "<style>body{background:#0b0d12;color:white;font:17px system-ui;max-width:430px;margin:auto;padding:20px}h2{color:#e9c583}section{display:grid;grid-template-columns:repeat(3,1fr);gap:9px}button,input{background:#20262f;color:white;border:0;border-radius:15px;font:inherit;padding:16px 6px}button:active,section button:nth-child(5){background:#e9c583;color:#0b0d12}input{width:100%;margin-bottom:10px}</style>"+
        "<h2>Vela TV · Remote</h2><p id=msg>Chọn Kết nối để ghép với TV</p><section id=keys></section><p>Gửi khi TV đang ở trình duyệt</p><input id=text maxlength=2048 placeholder='Từ khóa hoặc liên kết HTTPS'><button onclick='send(12)'>Tìm kiếm</button> <button onclick='send(13)'>Gửi link</button>"+
        "<script>const k=location.hash.slice(1),m=document.getElementById('msg');async function send(n){try{let r=await fetch('/',{method:'POST',body:k+'|'+n+'|'+(n>=12?document.getElementById('text').value:'')});m.textContent=await r.text()}catch(e){m.textContent='Mất kết nối. Quét lại QR.'}}"+
        "['Kết nối','TV','Quay lại','−10s','Phát / Dừng','+10s','CH −','Vừa xem','CH +','Phụ đề','Thông tin','Kết thúc'].forEach((v,n)=>{let b=document.createElement('button');b.textContent=v;b.onclick=()=>send(n);document.getElementById('keys').appendChild(b)})</script>";
    static void reply(DataOutputStream out,String text)throws IOException{
        byte[] b=text.getBytes(StandardCharsets.UTF_8);
        out.writeBytes("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Frame-Options: DENY\r\nContent-Length: "+b.length+"\r\nConnection: close\r\n\r\n");
        out.write(b);out.flush();
    }
    static boolean handle(Bridge bridge,Socket peer,String token,int first,String headers,DataInputStream in,DataOutputStream out)throws Exception{
        if(first==0x47455420){reply(out,HTML);return false;}
        if(first!=0x504f5354)return false;
        int len=0;for(String l:headers.split("\r\n"))if(l.regionMatches(true,0,"Content-Length:",0,15))len=Integer.parseInt(l.substring(15).trim());
        if(len<1||len>9000)return false;
        String[] f=new String(Bridge.read(in,len),StandardCharsets.UTF_8).split("\\|",3);
        if(f.length!=3||!token.equals(f[0]))return false;
        int n=Integer.parseInt(f[1]);if(n<0||n>13)return false;
        if(bridge.paired==null){
            if(n!=0){reply(out,"Bấm Kết nối trước");return false;}
            bridge.paired=peer.getInetAddress();
            bridge.b.runOnUiThread(()->{if(!bridge.closed&&bridge.dialog!=null)bridge.dialog.dismiss();});
        }
        if(!peer.getInetAddress().equals(bridge.paired))return false;
        if(n==11){reply(out,"Đã kết thúc");return true;}
        java.util.concurrent.FutureTask<String> task=new java.util.concurrent.FutureTask<>(()->{
            if(bridge.closed)return "Phiên đã đóng";
            if(n==0)return "Đã kết nối · Tối đa 60 phút";
            Activity a=top.get();
            if(a==null||!a.hasWindowFocus()||a.isFinishing())return "Đóng hộp thoại hoặc quay về Vela";
            if(n>=12){
                if(!(a instanceof Browser))return "Về trang chủ Vela trước";
                String q=f[2].trim();
                if(q.isEmpty()||q.length()>2048||n==13&&(!q.startsWith("https://")||Core.route(q).isEmpty()))return "Cần từ khóa hoặc link HTTPS";
                new AlertDialog.Builder(a).setTitle("Từ điện thoại").setMessage(q)
                    .setPositiveButton("Mở",(d,i)->((Browser)a).fromPhone(q,n==12)).setNegativeButton("Hủy",null).show();
                return "Xác nhận trên TV";
            }
            if(n==1){if(a instanceof Browser)a.startActivity(new android.content.Intent(a,LiveTV.class));else return "Về trang chủ trước";return "Đã mở TV";}
            if(n==2){a.onBackPressed();return "Quay lại";}
            if(a instanceof Cinema&&n==9){((Cinema)a).toggleSubs();return "Đã đổi phụ đề";}
            if(a instanceof LiveTV&&n==4){((LiveTV)a).pauseTv();return "Phát / Dừng";}
            if(n==9||n>=6&&n<=8&&!(a instanceof LiveTV)||n>=3&&n<=5&&!(a instanceof Cinema))return "Mở đúng trình phát trước";
            int code=new int[]{0,0,0,89,85,90,167,229,166,0,165}[n];
            a.dispatchKeyEvent(new KeyEvent(0,code));a.dispatchKeyEvent(new KeyEvent(1,code));return "Đã gửi";
        });
        bridge.b.runOnUiThread(task);reply(out,task.get(4,java.util.concurrent.TimeUnit.SECONDS));return false;
    }
}
