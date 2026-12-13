package nz.co.fordwalls.fwspend;
import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.text.DateFormat;
import java.util.*;

public class MainActivity extends Activity {
    final int BG=0xff101720,PANEL=0xff192637,INK=0xfff3f7fc,MUTED=0xffaab9ca,BLUE=0xff18599b;
    final NumberFormat money=NumberFormat.getCurrencyInstance(new Locale("en","NZ"));
    final ArrayList<Entry> entries=new ArrayList<>();
    Store store; TextView total; History adapter;
    static class Entry {
        final long id,cents,when; final String place;
        Entry(long i,long c,String p,long w){id=i;cents=c;place=p;when=w;}
    }
    static class Store extends SQLiteOpenHelper {
        Store(Context c){super(c,"spend.db",null,1);}
        public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE spend (_id INTEGER PRIMARY KEY AUTOINCREMENT, cents INTEGER NOT NULL CHECK(cents > 0), place TEXT NOT NULL, spent_at INTEGER NOT NULL)");}
        public void onUpgrade(SQLiteDatabase d,int oldV,int newV){throw new IllegalStateException("Missing migration");}
    }
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    GradientDrawable bg(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(12));return d;}
    String amount(long c){return money.format(BigDecimal.valueOf(c,2));}
    String date(long t){return DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(new Date(t));}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);store=new Store(this);
        LinearLayout root=column();root.setBackgroundColor(BG);
        root.setPadding(dp(16),dp(12),dp(16),dp(12));
        if(android.os.Build.VERSION.SDK_INT>=35) root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets bars=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(dp(16)+bars.left,dp(12)+bars.top,dp(16)+bars.right,dp(12)+bars.bottom);return i;});
        TextView title=text("FW Spend",26,INK);title.setTypeface(null,Typeface.BOLD);root.addView(title);
        LinearLayout panel=column();panel.setPadding(dp(16),dp(12),dp(16),dp(12));panel.setBackground(bg(PANEL));panel.addView(text("Total spent · NZD",14,MUTED));total=text("",32,INK);panel.addView(total);
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,-2);pp.topMargin=dp(12);pp.bottomMargin=dp(12);root.addView(panel,pp);
        Button add=new Button(this);add.setText("+ Add expenditure");add.setAllCaps(false);add.setTextSize(18);add.setTextColor(INK);add.setBackground(bg(BLUE));root.addView(add,new LinearLayout.LayoutParams(-1,dp(54)));add.setOnClickListener(v->edit(null));
        TextView h=text("History",18,INK);h.setPadding(0,dp(18),0,dp(8));root.addView(h);
        FrameLayout frame=new FrameLayout(this);ListView list=new ListView(this);list.setDivider(new android.graphics.drawable.ColorDrawable(BG));list.setDividerHeight(dp(6));adapter=new History();list.setAdapter(adapter);list.setOnItemClickListener((p,v,pos,id)->edit(entries.get(pos)));frame.addView(list,new FrameLayout.LayoutParams(-1,-1));
        TextView empty=text("No expenditure recorded yet.",16,MUTED);empty.setGravity(Gravity.CENTER);frame.addView(empty,new FrameLayout.LayoutParams(-1,-1));list.setEmptyView(empty);root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);root.requestApplyInsets();refresh();
    }
    void refresh(){
        entries.clear();BigDecimal sum=BigDecimal.ZERO;
        try(Cursor c=store.getReadableDatabase().query("spend",new String[]{"_id","cents","place","spent_at"},null,null,null,null,"spent_at DESC, _id DESC")){
            while(c.moveToNext()){Entry e=new Entry(c.getLong(0),c.getLong(1),c.getString(2),c.getLong(3));entries.add(e);sum=sum.add(BigDecimal.valueOf(e.cents,2));}
        }total.setText(money.format(sum));adapter.notifyDataSetChanged();
    }
    void edit(Entry e){
        LinearLayout form=column();form.setPadding(dp(22),dp(4),dp(22),dp(8));
        EditText cost=new EditText(this);cost.setHint("Amount paid (NZD)");cost.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);cost.setSingleLine(true);form.addView(cost);
        EditText place=new EditText(this);place.setHint("Where");place.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);place.setSingleLine(true);form.addView(place);
        Calendar time=Calendar.getInstance();if(e!=null){cost.setText(BigDecimal.valueOf(e.cents,2).toPlainString());place.setText(e.place);time.setTimeInMillis(e.when);}
        Button day=new Button(this),clock=new Button(this);day.setAllCaps(false);clock.setAllCaps(false);form.addView(day);form.addView(clock);
        Runnable labels=()->{day.setText(DateFormat.getDateInstance(DateFormat.MEDIUM).format(time.getTime()));clock.setText(DateFormat.getTimeInstance(DateFormat.SHORT).format(time.getTime()));};labels.run();
        day.setOnClickListener(v->new DatePickerDialog(this,(p,y,m,d)->{time.set(y,m,d);labels.run();},time.get(Calendar.YEAR),time.get(Calendar.MONTH),time.get(Calendar.DAY_OF_MONTH)).show());
        clock.setOnClickListener(v->new TimePickerDialog(this,(p,h,m)->{time.set(Calendar.HOUR_OF_DAY,h);time.set(Calendar.MINUTE,m);time.set(Calendar.SECOND,0);time.set(Calendar.MILLISECOND,0);labels.run();},time.get(Calendar.HOUR_OF_DAY),time.get(Calendar.MINUTE),android.text.format.DateFormat.is24HourFormat(this)).show());
        ScrollView scroll=new ScrollView(this);scroll.addView(form);
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(e==null?"Add expenditure":"Edit expenditure").setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Save",null);if(e!=null)builder.setNeutralButton("Delete",null);
        AlertDialog dialog=builder.create();dialog.show();
        dialog.getButton(-1).setOnClickListener(v->{
            long cents;String raw=cost.getText().toString().trim().replace(',','.');
            try{if(!raw.matches("[0-9]+(\\.[0-9]{1,2})?|\\.[0-9]{1,2}"))throw new NumberFormatException();cents=new BigDecimal(raw).movePointRight(2).longValueExact();if(cents<=0)throw new NumberFormatException();}
            catch(ArithmeticException|NumberFormatException ex){cost.setError("Enter a positive amount with up to two decimal places");return;}
            String where=place.getText().toString().trim();if(where.isEmpty()){place.setError("Enter where you spent it");return;}
            ContentValues values=new ContentValues();values.put("cents",cents);values.put("place",where);values.put("spent_at",time.getTimeInMillis());
            try{SQLiteDatabase db=store.getWritableDatabase();if(e==null)db.insertOrThrow("spend",null,values);else if(db.update("spend",values,"_id=?",new String[]{Long.toString(e.id)})!=1)throw new android.database.SQLException("Entry missing");}
            catch(android.database.SQLException ex){Toast.makeText(this,"Could not save expenditure",Toast.LENGTH_LONG).show();return;}dialog.dismiss();refresh();
        });
        if(e!=null)dialog.getButton(-3).setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Delete expenditure?").setMessage(e.place+" · "+amount(e.cents)).setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{try{store.getWritableDatabase().delete("spend","_id=?",new String[]{Long.toString(e.id)});dialog.dismiss();refresh();}catch(android.database.SQLException ex){Toast.makeText(this,"Could not delete expenditure",Toast.LENGTH_LONG).show();}}).show());
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }
    class History extends BaseAdapter {
        public int getCount(){return entries.size();}public Object getItem(int p){return entries.get(p);}public long getItemId(int p){return entries.get(p).id;}public boolean hasStableIds(){return true;}
        public View getView(int pos,View old,ViewGroup parent){Entry e=entries.get(pos);LinearLayout row=new LinearLayout(MainActivity.this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(14),dp(12),dp(14),dp(12));row.setBackground(bg(PANEL));LinearLayout left=column();left.addView(text(e.place,17,INK));left.addView(text(date(e.when),12,MUTED));row.addView(left,new LinearLayout.LayoutParams(0,-2,1));TextView value=text(amount(e.cents),18,INK);value.setTypeface(null,Typeface.BOLD);value.setPadding(dp(8),0,0,0);row.addView(value);return row;}
    }
    @Override protected void onDestroy(){if(store!=null)store.close();super.onDestroy();}
}
