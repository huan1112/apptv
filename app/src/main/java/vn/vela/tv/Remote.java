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
    private static final java.util.Map<Bridge,java.util.List<History.Entry>> shared=new java.util.WeakHashMap<>();
    static final String HTML="<meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>Vela Remote</title>"+
        "<style>body{background:#0b0d12;color:white;font:17px system-ui;max-width:430px;margin:auto;padding:20px}h2{color:#e9c583}section{display:grid;grid-template-columns:repeat(3,1fr);gap:9px}button,input{background:#20262f;color:white;border:0;border-radius:15px;font:inherit;padding:16px 6px}button:active,section button:nth-child(5){background:#e9c583;color:#0b0d12}input{width:100%;margin-bottom:10px}</style>"+
        "<h2>Vela TV · Remote</h2><p id=msg>Chọn Kết nối để ghép với TV</p><section id=keys></section><p>Gửi khi TV đang ở trình duyệt</p><input id=text maxlength=2048 placeholder='Từ khóa hoặc liên kết HTTPS'><button onclick='send(12)'>Tìm kiếm</button> <button onclick='send(13)'>Gửi link</button>"+
        "<div id=pad style='margin:18px 0;touch-action:none;text-align:center;background:#183032;padding:44px 8px;border-radius:18px'>Vuốt để di chuyển · Chạm để OK</div><section><button onclick='send(14)'>Âm −</button><button onclick='send(15)'>Âm +</button><button onclick='send(21)'>Phim</button></section><div id=films></div><script>const pad=document.getElementById('pad');let x,y;pad.onpointerdown=e=>{x=e.clientX;y=e.clientY;pad.setPointerCapture(e.pointerId)};pad.onpointerup=e=>{let a=e.clientX-x,b=e.clientY-y;send(Math.max(Math.abs(a),Math.abs(b))<18?20:Math.abs(a)>Math.abs(b)?(a<0?16:17):(b<0?18:19))};const k=location.hash.slice(1),m=document.getElementById('msg');async function send(n,row=0){try{let r=await fetch('/',{method:'POST',body:k+'|'+n+'|'+(n===22?row:n===12||n===13?document.getElementById('text').value:'')});let s=await r.text();if(n===21&&s.startsWith('[')){let box=document.getElementById('films');box.replaceChildren();JSON.parse(s).forEach((t,i)=>{let btn=document.createElement('button');btn.textContent=t;btn.onclick=()=>send(22,i);box.appendChild(btn)});m.textContent='Yêu thích và lịch sử'}else m.textContent=s}catch(e){m.textContent='Mất kết nối. Quét lại QR.'}}"+
        "['Kết nối','TV','Quay lại','−10s','Phát / Dừng','+10s','CH −','Vừa xem','CH +','Phụ đề','Thông tin','Kết thúc'].forEach((v,n)=>{let b=document.createElement('button');b.textContent=v;b.onclick=()=>send(n);document.getElementById('keys').appendChild(b)})</script>";
    static void reply(DataOutputStream out,String text)throws IOException{
        byte[] b=text.getBytes(StandardCharsets.UTF_8);
        out.writeBytes("HTTP/1.1 200 OK\r\nX-Content-Type-Options: nosniff\r\nContent-Type: "+(text==HTML?"text/html":"text/plain")+"; charset=utf-8\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Frame-Options: DENY\r\nContent-Length: "+b.length+"\r\nConnection: close\r\n\r\n");
        out.write(b);out.flush();
    }
    static boolean handle(Bridge bridge,Socket peer,String token,int first,String headers,DataInputStream in,DataOutputStream out)throws Exception{
        if(first==0x47455420){reply(out,HTML);return false;}
        if(first!=0x504f5354)return false;
        int len=0;for(String l:headers.split("\r\n"))if(l.regionMatches(true,0,"Content-Length:",0,15))len=Integer.parseInt(l.substring(15).trim());
        if(len<1||len>9000)return false;
        String[] f=new String(Bridge.read(in,len),StandardCharsets.UTF_8).split("\\|",3);
        if(f.length!=3||!token.equals(f[0]))return false;
        int n=Integer.parseInt(f[1]);if(n<0||n>22)return false;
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
            if(n==14||n==15){
                android.media.AudioManager audio=a.getSystemService(android.media.AudioManager.class);
                if(audio==null||audio.isVolumeFixed())return "Âm lượng do TV hoặc ampli quản lý";
                audio.adjustStreamVolume(3,n==14?-1:1,1);return "Đã điều chỉnh";
            }
            if(n>=16&&n<=20){
                int key=new int[]{21,22,19,20,23}[n-16];
                a.dispatchKeyEvent(new KeyEvent(0,key));a.dispatchKeyEvent(new KeyEvent(1,key));return "OK";
            }
            if(n==21||n==22){
                if(!(a instanceof Browser))return "Mở trang chủ trước";
                Browser b=(Browser)a;
                if(!shared.containsKey(bridge)){
                    new AlertDialog.Builder(b).setTitle("Chia sẻ danh sách phim?")
                        .setMessage("Cho điện thoại đã ghép xem tên phim yêu thích và lịch sử trong phiên này qua HTTP nội bộ?")
                        .setPositiveButton("Cho phép",(d,i)->shared.put(bridge,new java.util.ArrayList<>()))
                        .setNegativeButton("Hủy",null).show();
                    return "Cho phép trên TV rồi bấm Phim lần nữa";
                }
                java.util.List<History.Entry> entries=shared.get(bridge);
                if(n==21){
                    entries.clear();
                    java.util.Set<String> seen=new java.util.HashSet<>();
                    if(Quick.settings(b).getBoolean("remember",true))
                        for(History.Entry e:History.read(b))if(seen.add(e.link))entries.add(e);
                    for(History.Entry e:Lounge.films(b))if(seen.add(e.link))entries.add(e);
                    org.json.JSONArray titles=new org.json.JSONArray();
                    for(History.Entry e:entries)titles.put(e.title);
                    return titles.toString();
                }
                int at=Integer.parseInt(f[2]);
                if(at<0||at>=entries.size())return "Mở lại danh sách";
                History.Entry e=entries.get(at);
                History.ask(b,e,pos->b.replay(e,pos));return "Đang mở phim";
            }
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
