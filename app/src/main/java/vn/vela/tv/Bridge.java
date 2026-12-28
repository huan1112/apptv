package vn.vela.tv;
import android.app.*;
import android.widget.*;
import android.graphics.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import java.util.*;
import java.util.concurrent.*;

final class Bridge {
    static final SecureRandom RNG=new SecureRandom();
    final Browser b;
    final byte[] secret=new byte[16];
    volatile ServerSocket server;
    volatile boolean closed;
    boolean remote,saving;volatile InetAddress paired;
    AlertDialog dialog;
    Bridge(Browser b){this.b=b;RNG.nextBytes(secret);}
    static void menu(Browser b){
        new AlertDialog.Builder(b).setTitle("Điện thoại và thư viện").setItems(new String[]{
            "Hiện QR trên TV để nhận liên kết hoặc đồng bộ","Đồng bộ trên điện thoại bằng địa chỉ QR","Quét thư mục đã ghim",b.bridge!=null&&!b.bridge.closed&&b.bridge.remote?"Ngắt remote điện thoại":"Điều khiển TV bằng QR"},(d,i)->{
            if(i==0){if(b.bridge!=null)b.bridge.close();b.bridge=new Bridge(b);b.bridge.start();}
            if(i==1)new Bridge(b).client();
            if(i==2)b.index.scan(true);
            if(i==3){
                boolean stop=b.bridge!=null&&!b.bridge.closed&&b.bridge.remote;
                if(b.bridge!=null)b.bridge.close();
                if(stop)return;
                b.bridge=new Bridge(b);b.bridge.remote=true;b.bridge.start();
            }
        }).show();
    }
    static void backup(Browser b){
        if(b.bridge!=null)b.bridge.close();
        b.bridge=new Bridge(b);b.bridge.saving=true;b.bridge.start();
    }
    private static final String BACKUP="<meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>Vela sao lưu</title>"+
        "<style>body{background:#0b0d12;color:white;font:17px system-ui;max-width:460px;margin:auto;padding:20px}h2{color:#e9c583}button,textarea{width:100%;box-sizing:border-box;border:0;border-radius:14px;padding:14px;font:inherit;background:#20262f;color:white}button{background:#e9c583;color:#0b0d12;margin:10px 0}</style>"+
        "<h2>Vela TV · Sao lưu</h2><button id=s>Tải bản sao lưu về điện thoại</button><p>Để khôi phục: chọn tệp đã tải (hoặc dán nội dung), rồi bấm Khôi phục.</p><input id=f type=file><textarea id=t rows=7></textarea><button id=r>Khôi phục lên TV</button><p id=m></p>"+
        "<script>const k=location.hash.slice(1),m=document.getElementById('m'),t=document.getElementById('t');"+
        "async function post(body){try{let r=await fetch('/',{method:'POST',body:body});if(!r.ok)throw 0;return await r.text()}catch(e){m.textContent='Mất kết nối. Quét lại QR trên TV.';return null}}"+
        "document.getElementById('s').onclick=async()=>{let v=await post(k+'\\nsave\\n');if(v===null)return;t.value=v;let a=document.createElement('a');a.href=URL.createObjectURL(new Blob([v],{type:'application/json'}));a.download='vela-backup.json';a.click();m.textContent='Nếu không thấy tệp tải về, hãy chép toàn bộ chữ trong ô và cất giữ.'};"+
        "document.getElementById('f').onchange=async e=>{if(e.target.files[0])t.value=await e.target.files[0].text()};"+
        "document.getElementById('r').onclick=async()=>{let v=await post(k+'\\nload\\n'+t.value);if(v!==null)m.textContent=v};</script>";
    private boolean handleBackup(String token,int first,String headers,DataInputStream in,DataOutputStream out)throws Exception{
        if(first==0x47455420){respond(out,"text/html",BACKUP);return false;}
        int length=0;
        for(String l:headers.split("\r\n"))if(l.regionMatches(true,0,"Content-Length:",0,15))length=Integer.parseInt(l.substring(15).trim());
        if(length<1||length>512000)return false;
        String[] f=new String(read(in,length),StandardCharsets.UTF_8).split("\n",3);
        if(f.length!=3||!token.equals(f[0]))return false;
        if(f[1].equals("save")){respond(out,"application/json",Backup.save(b));return false;}
        if(!f[1].equals("load"))return false;
        Map<String,Map<String,Object>> data;
        try{data=Backup.decode(f[2]);}
        catch(org.json.JSONException e){respond(out,"text/plain","Đây không phải tệp sao lưu của Vela.");return false;}
        respond(out,"text/plain","Đã gửi. Chọn Khôi phục trên TV để xác nhận.");
        b.runOnUiThread(()->{
            if(closed||b.isDestroyed())return;close();
            new AlertDialog.Builder(b).setTitle("Khôi phục từ điện thoại?")
                .setMessage("Ghim, yêu thích, lịch sử và cài đặt trên TV sẽ được thay bằng bản sao lưu.")
                .setPositiveButton("Khôi phục",(d,i)->{Backup.restore(b,data);b.shelf.refresh();b.updateHome();Quick.say(b,"Đã khôi phục. Mở lại Vela để áp dụng đầy đủ.");})
                .setNegativeButton("Hủy",null).show();
        });
        return true;
    }
    private static void respond(DataOutputStream out,String type,String text)throws IOException{
        byte[] body=text.getBytes(StandardCharsets.UTF_8);
        out.writeBytes("HTTP/1.1 200 OK\r\nContent-Type: "+type+"; charset=utf-8\r\nX-Content-Type-Options: nosniff\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Frame-Options: DENY\r\nContent-Length: "+body.length+"\r\nConnection: close\r\n\r\n");
        out.write(body);out.flush();
    }
    void close(){
        closed=true;try{if(server!=null)server.close();}catch(Exception ignored){}
        if(dialog!=null&&dialog.isShowing())dialog.dismiss();
    }
    static InetAddress local()throws Exception{
        for(NetworkInterface nic:Collections.list(NetworkInterface.getNetworkInterfaces()))
            if(nic.isUp()&&!nic.isLoopback())for(InetAddress addr:Collections.list(nic.getInetAddresses()))
                if(addr instanceof Inet4Address&&addr.isSiteLocalAddress())return addr;
        throw new IOException();
    }
    void start(){
        new Thread(()->{
            try(ServerSocket s=new ServerSocket(0,3,local())){
                server=s;s.setSoTimeout(1500);
                String token=Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
                String url="http://"+s.getInetAddress().getHostAddress()+":"+s.getLocalPort()+"/#"+token;
                b.runOnUiThread(()->show(url));
                long born=System.nanoTime();
                while(!closed&&System.nanoTime()-born<TimeUnit.MINUTES.toNanos(paired==null?3:60))try(Socket peer=s.accept()){
                    if(!peer.getInetAddress().isSiteLocalAddress())continue;
                    peer.setSoTimeout(5000);if(handle(peer,token))break;
                }catch(Exception ignored){}
            }catch(Exception e){if(!closed)b.runOnUiThread(()->Quick.say(b,"Kết nối cùng mạng Wi-Fi hoặc LAN riêng trước"));}
            finally{b.runOnUiThread(this::close);}
        },"VelaPair").start();
    }
    void show(String url){
        if(closed||b.isFinishing()||b.isDestroyed())return;
        Qr q=new Qr(url);Bitmap bmp=Bitmap.createBitmap(296,296,Bitmap.Config.RGB_565);
        Canvas canvas=new Canvas(bmp);canvas.drawColor(Color.WHITE);Paint black=new Paint();
        for(int y=0;y<29;y++)for(int x=0;x<29;x++)if(q.dark[y][x])canvas.drawRect(32+x*8,32+y*8,40+x*8,40+y*8,black);
        ImageView img=new ImageView(b);img.setImageBitmap(bmp);img.setAdjustViewBounds(true);
        img.setMaxHeight((int)(b.getResources().getDisplayMetrics().heightPixels*.52));
        dialog=new AlertDialog.Builder(b).setTitle(remote?"Remote · Quét trong 3 phút":saving?"Sao lưu  ·  Quét trong 3 phút":"Quét QR  ·  3 phút")
            .setMessage(saving?"Chỉ dùng Wi-Fi nhà. Quét bằng điện thoại để tải bản sao lưu hoặc gửi bản cũ lên TV.":remote?"Chỉ dùng Wi-Fi riêng tin cậy. Quét và bấm Kết nối. HTTP nội bộ, tối đa 60 phút. Ngắt tại Điện thoại.":"Chỉ dùng mạng riêng tin cậy. Mở QR để gửi link hoặc sao chép địa chỉ QR vào Vela trên điện thoại để gộp lịch sử hai máy.")
            .setView(img).setNegativeButton("Đóng",null).setOnDismissListener(d->{if(!remote||paired==null)close();}).show();
    }
    static byte[] crypt(byte[] key,byte[] data,boolean encrypt,int direction)throws Exception{
        byte[] nonce=new byte[12];
        if(encrypt)RNG.nextBytes(nonce);else{if(data.length<28)throw new IOException();System.arraycopy(data,0,nonce,0,12);}
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(encrypt?Cipher.ENCRYPT_MODE:Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));
        c.updateAAD(new byte[]{(byte)direction});
        if(!encrypt)return c.doFinal(data,12,data.length-12);
        byte[] result=c.doFinal(data),out=Arrays.copyOf(nonce,12+result.length);
        System.arraycopy(result,0,out,12,result.length);return out;
    }
    static byte[] read(DataInputStream in,int len)throws IOException{
        if(len<0||len>512000)throw new IOException();byte[] data=new byte[len];in.readFully(data);return data;
    }
    static List<History.Entry> merge(List<History.Entry> mine,List<History.Entry> theirs){
        List<History.Entry> all=new ArrayList<>(mine);
        for(History.Entry e:theirs)if(e.link.equals(History.safe(e.link))&&e.title.length()<=1024&&e.pos>=0&&e.duration>=0&&e.stamp<=System.currentTimeMillis()+300000L)all.add(e);
        all.sort((x,y)->Long.compare(y.stamp,x.stamp));
        Set<String> seen=new HashSet<>();all.removeIf(e->!seen.add(e.link));
        return all.subList(0,Math.min(40,all.size()));
    }
    byte[] sync(byte[] input)throws Exception{
        List<History.Entry> other=History.decode(new String(input,StandardCharsets.UTF_8));
        FutureTask<byte[]> task=new FutureTask<>(()->{
            if(closed||b.isDestroyed()||!Quick.settings(b).getBoolean("remember",true))throw new IOException();
            List<History.Entry> result=merge(History.read(b),other);
            History.write(b,result);b.updateHome();return History.encode(result).getBytes(StandardCharsets.UTF_8);
        });b.runOnUiThread(task);return task.get(10,TimeUnit.SECONDS);
    }
    boolean handle(Socket peer,String token)throws Exception{
        DataInputStream in=new DataInputStream(new BufferedInputStream(peer.getInputStream()));
        DataOutputStream out=new DataOutputStream(peer.getOutputStream());
        int first=in.readInt();
        if(!remote&&!saving&&first==0x56454c41){
            byte[] answer=crypt(secret,sync(crypt(secret,read(in,in.readInt()),false,1)),true,2);
            out.writeInt(answer.length);out.write(answer);out.flush();b.runOnUiThread(()->Quick.say(b,"Đã đồng bộ lịch sử"));return true;
        }
        if(first!=0x47455420&&first!=0x504f5354)return false;
        StringBuilder h=new StringBuilder();
        while(h.length()<8192){int v=in.read();if(v<0)return false;h.append((char)v);
            if(v==10&&h.length()>=4&&h.substring(h.length()-4).equals("\r\n\r\n"))break;}
        if(remote)return Remote.handle(this,peer,token,first,h.toString(),in,out);
        if(saving)return handleBackup(token,first,h.toString(),in,out);
        String html="<meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><body style='background:#0b0d12;color:white;font:18px sans-serif;padding:24px'><h2>Vela TV</h2>";
        boolean sent=false;
        if(first==0x47455420){
            html+="<form method=post action='/'><input id=k type=hidden name=k><input style='width:100%;padding:12px' name=u type=url required placeholder='https://…'><p><button style='padding:14px;background:#e9c583'>Gửi lên TV</button></form><script>document.getElementById('k').value=location.hash.slice(1)</script>";
        }else{
            int length=0;
            for(String l:h.toString().split("\r\n"))if(l.toLowerCase(Locale.ROOT).startsWith("content-length:"))length=Integer.parseInt(l.substring(15).trim());
            if(length<1||length>16000)return false;
            String data=new String(read(in,length),StandardCharsets.UTF_8);
            if(!data.startsWith("k="+token+"&u="))return false;
            String url=URLDecoder.decode(data.substring(token.length()+5),"UTF-8").trim();
            URI uri=URI.create(url);
            if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||url.length()>4096)return false;
            sent=true;html+="Chọn Mở trên TV để xác nhận.";
            b.runOnUiThread(()->{if(closed||b.isDestroyed())return;close();
                new AlertDialog.Builder(b).setTitle("Liên kết từ điện thoại").setMessage(url)
                    .setPositiveButton("Mở",(d,i)->b.openPinned(url)).setNegativeButton("Hủy",null).show();});
        }
        byte[] page=html.getBytes(StandardCharsets.UTF_8);
        out.writeBytes("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Frame-Options: DENY\r\nContent-Length: "+page.length+"\r\nConnection: close\r\n\r\n");
        out.write(page);out.flush();return sent;
    }
    void client(){
        EditText text=new EditText(b);text.setHint("Dán địa chỉ QR từ TV");text.setSingleLine();
        new AlertDialog.Builder(b).setTitle("Gộp lịch sử trên hai thiết bị").setView(text)
            .setMessage("Chỉ dán mã do TV của bạn hiển thị. Hai máy sẽ chia sẻ tối đa 40 mục gần nhất, gồm tên và liên kết video. Bật ghi nhớ ở cả hai máy.")
            .setNegativeButton("Hủy",null).setPositiveButton("Đồng bộ",(d,i)->{
                String url=text.getText().toString().trim();
                if(!Quick.settings(b).getBoolean("remember",true)){Quick.say(b,"Hãy bật ghi nhớ trước");return;}
                byte[] history=History.encode(History.read(b)).getBytes(StandardCharsets.UTF_8);
                new Thread(()->{
                    try(Socket sock=new Socket()){
                        URI u=URI.create(url);
                        if(!"http".equals(u.getScheme())||u.getHost()==null||!u.getHost().matches("[0-9.]+")||u.getPort()<1024)throw new IOException();
                        InetAddress addr=InetAddress.getByName(u.getHost());if(!addr.isSiteLocalAddress())throw new IOException();
                        byte[] key=Base64.getUrlDecoder().decode(u.getFragment());if(key.length!=16)throw new IOException();
                        sock.connect(new InetSocketAddress(addr,u.getPort()),5000);sock.setSoTimeout(10000);
                        DataOutputStream out=new DataOutputStream(sock.getOutputStream());
                        byte[] body=crypt(key,history,true,1);out.writeInt(0x56454c41);out.writeInt(body.length);out.write(body);out.flush();
                        DataInputStream in=new DataInputStream(sock.getInputStream());sync(crypt(key,read(in,in.readInt()),false,2));
                        b.runOnUiThread(()->Quick.say(b,"Đã đồng bộ"));
                    }catch(Exception ex){b.runOnUiThread(()->Quick.say(b,"Kiểm tra mã, Wi-Fi và ghi nhớ lịch sử trên TV"));}
                },"VelaSync").start();
            }).show();
    }
}
