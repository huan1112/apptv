package vn.vela.tv;
import android.app.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.util.*;
import java.text.Normalizer;

final class LibraryPanel extends Dialog {
    private final Browser owner;
    final GridView list;
    final EditText search;
    final Button pin;
    private int dp(int n){return Math.round(n*owner.getResources().getDisplayMetrics().density);}
    private GradientDrawable tile(int fill,int stroke,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(radius));g.setStroke(dp(1),stroke);return g;
    }
    private TextView label(int size,int color){
        TextView t=new TextView(owner);t.setTextSize(size);t.setTextColor(color);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);t.setGravity(Gravity.CENTER_VERTICAL);return t;
    }
    private Button action(LinearLayout line,String name,Runnable run){
        Button b=new Button(owner);owner.style(b);b.setAllCaps(false);b.setText(name);b.setMinimumWidth(0);b.setMinWidth(0);
        b.setTextSize(14);b.setOnClickListener(v->run.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(46));p.leftMargin=dp(8);line.addView(b,p);return b;
    }
    private static String fold(String s){
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT),Normalizer.Form.NFD).replaceAll("\\p{M}+","").replace('đ','d').trim();
    }
    private final List<PublicDrive> rows=new ArrayList<>();
    private List<Smart> keys;
    private final Map<String,List<PublicDrive>> groups=new HashMap<>();
    private final Map<String,String> groupIds=new HashMap<>();
    private List<PublicDrive> versions(PublicDrive f){return groups.get(groupIds.get(f.id));}
    private String display(PublicDrive f){
        List<PublicDrive> options=versions(f);
        return options!=null&&options.size()>1?"["+options.size()+" bản]  "+f.title:f.title;
    }
    private String state;
    private Runnable filter;
    private void fill(List<PublicDrive> items){
        rows.clear();rows.addAll(items);keys=Smart.batch(items);
    }
    /** Swap in fresher rows without losing the typed filter or the focused row. */
    void update(List<PublicDrive> items,String label){
        Object focus=list.getSelectedItem();boolean had=list.hasFocus();
        state=label;fill(items);filter.run();
        if(focus!=null)for(int i=0;i<list.getCount();i++)
            if(((PublicDrive)list.getItemAtPosition(i)).id.equals(((PublicDrive)focus).id)){list.setSelection(i);break;}
        if(had&&list.getCount()>0)list.requestFocus();
    }
    private static boolean covers(Browser b){return Quick.settings(b).getBoolean("covers",true);}
    interface Open {void select(PublicDrive file,int index,String query);}
    LibraryPanel(Browser b,PublicDrive dir,List<PublicDrive> items,String state,boolean local,boolean root,
                 Runnable up,Runnable refresh,Open open,String query,int selection){
        super(b);owner=b;this.state=state;fill(items);requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box=new LinearLayout(b);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(18),dp(14),dp(18),dp(14));
        LinearLayout header=new LinearLayout(b);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView name=label(21,Color.WHITE);name.setTypeface(Typeface.DEFAULT_BOLD);name.setText(dir.title);
        header.addView(name,new LinearLayout.LayoutParams(0,-1,1));
        pin=action(header,"",()->{b.shelf.toggle(dir);pinText(dir);});
        pinText(dir);Vista.accent(pin);if(dir.id.isEmpty())pin.setVisibility(View.GONE);
        action(header,local?"Cập nhật":"Quét lại",()->{dismiss();refresh.run();});
        action(header,root?"Đóng":"Quay lại",up);
        box.addView(header,new LinearLayout.LayoutParams(-1,dp(48)));
        LinearLayout tools=new LinearLayout(b);tools.setGravity(Gravity.CENTER_VERTICAL);
        search=new EditText(b);b.style(search);search.setTextSize(15);search.setHint("Tìm trong thư mục");search.setHintTextColor(Ui.MUTED);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        tools.addView(search,new LinearLayout.LayoutParams(0,dp(43),1));
        action(tools,"Mic",this::dictate).setContentDescription("Tìm phim bằng giọng nói");
        TextView count=label(13,Ui.MUTED);count.setPadding(dp(16),0,dp(6),0);
        tools.addView(count);box.addView(tools,new LinearLayout.LayoutParams(-1,dp(63)));
        list=new GridView(b);list.setVerticalSpacing(dp(6));list.setHorizontalSpacing(dp(8));list.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        list.setOnFocusChangeListener((v,on)->{View x=list.getSelectedView();if(x!=null)x.setSelected(on);});
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));list.setCacheColorHint(Color.TRANSPARENT);
        FrameLayout area=new FrameLayout(b);area.addView(list);box.addView(area,new LinearLayout.LayoutParams(-1,0,1));
        TextView empty=label(16,Ui.MUTED);empty.setGravity(Gravity.CENTER);empty.setText("Không tìm thấy mục phù hợp");
        area.addView(empty);list.setEmptyView(empty);
        List<PublicDrive> shown=new ArrayList<>(items);
        Map<String,String> stateMap=new HashMap<>();for(History.Entry e:History.read(b))stateMap.put(e.link,e.pos>0?Quick.clock(e.pos):"✓");
        Map<String,long[]> marks=new HashMap<>();for(History.Entry e:History.read(b))marks.put(e.link,new long[]{e.pos,e.duration});
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return shown.size();}
            public Object getItem(int i){return shown.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent){
                if(covers(b)){
                    Poster p=recycled instanceof Poster?(Poster)recycled:new Poster(b,104);
                    if(p!=recycled)p.setLayoutParams(new AbsListView.LayoutParams(-1,-2));
                    PublicDrive f=shown.get(i);long[] seen=marks.get(f.folder?null:f.page());
                    p.show(display(f),f.folder?"▤":"▶",seen==null?0:seen[0]==0?1:seen[1]>0?(float)seen[0]/seen[1]:0);
                    Art.cover(p.picture,f,b.index);return p;
                }
                LinearLayout row=recycled instanceof Poster?null:(LinearLayout)recycled;
                if(row==null){
                    row=new LinearLayout(b);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(14),0,dp(14),0);
                    row.setLayoutParams(new AbsListView.LayoutParams(-1,dp(54)));
                    StateListDrawable bg=new StateListDrawable();
                    for(int attr:new int[]{android.R.attr.state_pressed,android.R.attr.state_selected})
                        bg.addState(new int[]{attr},tile(Ui.RAISED,Ui.GOLD,12));
                    bg.addState(new int[]{},tile(Ui.PANEL,Ui.PANEL,12));row.setBackground(bg);
                    TextView icon=label(13,Ui.GOLD);icon.setGravity(Gravity.CENTER);
                    icon.setBackground(tile(0xff2a2620,0xff3a3327,8));row.addView(icon,new LinearLayout.LayoutParams(dp(44),dp(30)));
                    TextView title=label(16,Ui.TEXT);title.setPadding(dp(14),0,dp(10),0);
                    row.addView(title,new LinearLayout.LayoutParams(0,-1,1));row.addView(label(18,Ui.MUTED));
                }
                PublicDrive f=shown.get(i);
                ((TextView)row.getChildAt(0)).setText(f.folder?"MỞ":"▶");
                ((TextView)row.getChildAt(1)).setText(display(f));
                ((TextView)row.getChildAt(2)).setText(f.folder?"›":stateMap.getOrDefault(f.page(),"Phát"));
                return row;
            }
        };
        list.setNumColumns(covers(b)?4:1);list.setAdapter(adapter);
        Button look=action(tools,covers(b)?"Danh sách":"Ảnh bìa",()->{});
        look.setOnClickListener(v->{
            Quick.settings(b).edit().putBoolean("covers",!covers(b)).apply();look.setText(covers(b)?"Danh sách":"Ảnh bìa");
            list.setNumColumns(covers(b)?4:1);list.setAdapter(adapter);if(!shown.isEmpty())list.requestFocus();
        });
        list.setOnItemClickListener((v,r,i,id)->{
            PublicDrive selected=shown.get(i);
            List<PublicDrive> options=versions(selected);
            String typed=search.getText().toString();
            if(options==null||options.size()==1){open.select(selected,i,typed);return;}
            String[] titles=new String[options.size()];
            for(int j=0;j<titles.length;j++){String t=options.get(j).title;titles[j]=Smart.of(t).badge()+" · "+t;}
            new AlertDialog.Builder(b).setTitle("Chọn bản phim · theo tên tệp").setItems(titles,(d,j)->open.select(options.get(j),i,typed)).show();
        });
        list.setOnItemLongClickListener((v,r,i,id)->{
            PublicDrive f=shown.get(i);if(f.folder){b.shelf.toggle(f);return true;}
            Studio.details(b,f,()->{
                stateMap.clear();marks.clear();
                for(History.Entry e:History.read(b)){stateMap.put(e.link,e.pos>0?Quick.clock(e.pos):"✓");marks.put(e.link,new long[]{e.pos,e.duration});}
                adapter.notifyDataSetChanged();
            });return true;
        });
        search.setHint("Tìm phim · Giữ OK để xem thêm");
        filter=()->{
            String[] words=Smart.of(search.getText().toString()).query.split(" ");
            shown.clear();groups.clear();groupIds.clear();
            boolean combine=Quick.settings(b).getBoolean("group",true);
            outer:for(int i=0;i<keys.size();i++){
                Smart m=keys.get(i);PublicDrive f=rows.get(i);
                for(String w:words)if(!m.query.contains(w))continue outer;
                if(combine&&!f.folder&&m.base.length()>2){
                    groupIds.put(f.id,m.base);
                    List<PublicDrive> same=groups.computeIfAbsent(m.base,k->new ArrayList<>());same.add(f);
                    if(same.size()>1)continue;
                }
                shown.add(f);
            }
            adapter.notifyDataSetChanged();count.setText(shown.size()+" mục  ·  "+this.state);
        };
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence t,int s,int c,int a){}
            public void onTextChanged(CharSequence t,int s,int before,int c){}
            public void afterTextChanged(Editable t){filter.run();}
        });
        search.setText(query);search.setSelection(query.length());
        setContentView(box);getWindow().setBackgroundDrawable(tile(0xff10131a,Ui.LINE,22));
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        getWindow().setDimAmount(.72f);setOnCancelListener(d->up.run());
        if(!shown.isEmpty()){list.requestFocus();list.setSelection(Math.min(selection,shown.size()-1));}
    }
    private void dictate(){
        owner.voice.start(owner,search,s->{
            if(!isShowing())return;
            search.setText(s);search.setSelection(s.length());
            if(list.getCount()>0){list.requestFocus();list.setSelection(0);}
            else search.requestFocus();
        });
    }
    @Override public boolean onKeyDown(int k,KeyEvent e){
        if(k==KeyEvent.KEYCODE_SEARCH||k==KeyEvent.KEYCODE_VOICE_ASSIST){
            if(e.getRepeatCount()==0)dictate();return true;
        }
        if(k==KeyEvent.KEYCODE_MENU && pin.getVisibility()==View.VISIBLE){if(e.getRepeatCount()==0)pin.performClick();return true;}
        return super.onKeyDown(k,e);
    }
    private void pinText(PublicDrive dir){pin.setText(owner.shelf.name(dir.page())==null?"★  Ghim":"Bỏ ghim");}
    @Override public void show(){
        super.show();android.util.DisplayMetrics m=owner.getResources().getDisplayMetrics();
        getWindow().setLayout((int)(m.widthPixels*.94f),(int)(m.heightPixels*.94f));
    }
}
