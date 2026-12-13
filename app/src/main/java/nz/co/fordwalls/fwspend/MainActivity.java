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
import android.net.Uri;
import android.provider.MediaStore;
import androidx.core.content.FileProvider;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.io.File;

public class MainActivity extends Activity {
    final int BG=0xff101720,PANEL=0xff192637,INK=0xfff3f7fc,MUTED=0xffaab9ca,BLUE=0xff18599b;
    final NumberFormat money=NumberFormat.getCurrencyInstance(new Locale("en","NZ"));
    final ArrayList<Entry> entries=new ArrayList<>();
    Store store; TextView total; History adapter;
    static final String[] CATEGORIES={"Fuel","Food","Groceries","Maintenance","Vehicle","Eating out","Shopping","Bills","Rent / housing","Utilities","Insurance","Health","Entertainment","Travel","Work","Subscriptions","Gifts","Other"};
    static final int CAMERA=101,GALLERY=102;
    File receiptPhoto; boolean scanning=false;
    static class Entry {
        final long id,cents,when; final String place,category,what;
        Entry(long i,long c,String p,long w,String cat,String desc){id=i;cents=c;place=p;when=w;category=cat;what=desc;}
    }
    static class Store extends SQLiteOpenHelper {
        Store(Context c){super(c,"spend.db",null,4);}
        public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE spend (_id INTEGER PRIMARY KEY AUTOINCREMENT, cents INTEGER NOT NULL CHECK(cents > 0), place TEXT NOT NULL, spent_at INTEGER NOT NULL, category TEXT NOT NULL DEFAULT '', what TEXT NOT NULL DEFAULT '')");Planner.createTable(d);}
        public void onUpgrade(SQLiteDatabase d,int oldV,int newV){if(oldV<2)d.execSQL("ALTER TABLE spend ADD COLUMN category TEXT NOT NULL DEFAULT ''");if(oldV<3)Planner.createTable(d);if(oldV<4)d.execSQL("ALTER TABLE spend ADD COLUMN what TEXT NOT NULL DEFAULT ''");}
    }
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    GradientDrawable bg(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(12));return d;}
    String amount(long c){return money.format(BigDecimal.valueOf(c,2));}
    String date(long t){return DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(new Date(t));}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);store=new Store(this);if(b!=null && b.getString("receiptPath")!=null)receiptPhoto=new File(b.getString("receiptPath"));
        LinearLayout root=column();root.setBackgroundColor(BG);
        root.setPadding(dp(16),dp(12),dp(16),dp(12));
        if(android.os.Build.VERSION.SDK_INT>=35) root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets bars=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(dp(16)+bars.left,dp(12)+bars.top,dp(16)+bars.right,dp(12)+bars.bottom);return i;});
        TextView title=text("FW Spend",26,INK);title.setTypeface(null,Typeface.BOLD);root.addView(title);
        LinearLayout panel=column();panel.setPadding(dp(16),dp(12),dp(16),dp(12));panel.setBackground(bg(PANEL));panel.addView(text("Total spent · NZD",14,MUTED));total=text("",32,INK);panel.addView(total);
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,-2);pp.topMargin=dp(12);pp.bottomMargin=dp(12);root.addView(panel,pp);
        Button add=new Button(this);add.setText("+ Add expenditure");add.setAllCaps(false);add.setTextSize(18);add.setTextColor(INK);add.setBackground(bg(BLUE));root.addView(add,new LinearLayout.LayoutParams(-1,dp(54)));add.setOnClickListener(v->edit(null));
        LinearLayout actions=new LinearLayout(this);
        Button scan=new Button(this), stats=new Button(this);scan.setText("Scan receipt");stats.setText("Stats");scan.setAllCaps(false);stats.setAllCaps(false);
        actions.addView(scan,new LinearLayout.LayoutParams(0,dp(52),1));actions.addView(stats,new LinearLayout.LayoutParams(0,dp(52),1));Button plan=new Button(this);plan.setText("Plan");plan.setAllCaps(false);actions.addView(plan,new LinearLayout.LayoutParams(0,dp(52),1));root.addView(actions);
        Button dataButton=new Button(this);dataButton.setText("Backup / export");dataButton.setAllCaps(false);root.addView(dataButton,new LinearLayout.LayoutParams(-1,dp(46)));dataButton.setOnClickListener(v->new SpendData(this).show());
        plan.setOnClickListener(v->new Planner(this).show());
        scan.setOnClickListener(v->chooseReceipt());stats.setOnClickListener(v->showStats());
        TextView h=text("History",18,INK);h.setPadding(0,dp(18),0,dp(8));root.addView(h);
        FrameLayout frame=new FrameLayout(this);ListView list=new ListView(this);list.setDivider(new android.graphics.drawable.ColorDrawable(BG));list.setDividerHeight(dp(6));adapter=new History();list.setAdapter(adapter);list.setOnItemClickListener((p,v,pos,id)->edit(entries.get(pos)));frame.addView(list,new FrameLayout.LayoutParams(-1,-1));
        TextView empty=text("No expenditure recorded yet.",16,MUTED);empty.setGravity(Gravity.CENTER);frame.addView(empty,new FrameLayout.LayoutParams(-1,-1));list.setEmptyView(empty);root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);root.requestApplyInsets();refresh();
    }
    void refresh(){
        entries.clear();BigDecimal sum=BigDecimal.ZERO;
        try(Cursor c=store.getReadableDatabase().query("spend",new String[]{"_id","cents","place","spent_at","category","what"},null,null,null,null,"spent_at DESC, _id DESC")){
            while(c.moveToNext()){Entry e=new Entry(c.getLong(0),c.getLong(1),c.getString(2),c.getLong(3),c.getString(4),c.getString(5));entries.add(e);sum=sum.add(BigDecimal.valueOf(e.cents,2));}
        }total.setText(money.format(sum));adapter.notifyDataSetChanged();
    }
    void edit(Entry e){edit(e,null);}
    void edit(Entry e,ReceiptParser.Result receipt){
        LinearLayout form=column();form.setPadding(dp(22),dp(4),dp(22),dp(8));
        EditText cost=new EditText(this);cost.setHint("Amount paid (NZD)");cost.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);cost.setSingleLine(true);form.addView(cost);
        EditText place=new EditText(this);place.setHint("Where");place.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);place.setSingleLine(true);form.addView(place);
        EditText what=new EditText(this);what.setHint("What was purchased? (optional)");what.setSingleLine(true);what.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);form.addView(what);
        AutoCompleteTextView category=new AutoCompleteTextView(this);category.setHint("Category (optional)");category.setSingleLine(true);category.setThreshold(1);
        TreeSet<String> cats=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);cats.addAll(Arrays.asList(CATEGORIES));for(Entry item:entries)if(!item.category.isEmpty())cats.add(item.category);
        category.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_dropdown_item_1line,new ArrayList<>(cats)));LinearLayout catRow=new LinearLayout(this);catRow.addView(category,new LinearLayout.LayoutParams(0,-2,1));Button choose=new Button(this);choose.setText("Choose");choose.setAllCaps(false);catRow.addView(choose);form.addView(catRow);choose.setOnClickListener(v->{String[] options=cats.toArray(new String[0]);new AlertDialog.Builder(this).setTitle("Choose category").setItems(options,(x,n)->category.setText(options[n],false)).setNeutralButton("Clear",(x,n)->category.setText("",false)).setNegativeButton("Cancel",null).show();});category.setOnClickListener(v->category.showDropDown());
        Calendar time=Calendar.getInstance();if(e!=null){cost.setText(BigDecimal.valueOf(e.cents,2).toPlainString());place.setText(e.place);what.setText(e.what);time.setTimeInMillis(e.when);category.setText(e.category,false);}
        if(receipt!=null){if(receipt.amount!=null)cost.setText(receipt.amount);if(receipt.merchant!=null)place.setText(receipt.merchant);
            if(receipt.date!=null)time.set(receipt.date.getYear(),receipt.date.getMonthValue()-1,receipt.date.getDayOfMonth());
            if(receipt.time!=null){time.set(Calendar.HOUR_OF_DAY,receipt.time.getHour());time.set(Calendar.MINUTE,receipt.time.getMinute());}
            form.addView(text("Check all receipt details. Missing date or time defaults to now.",13,MUTED),0);
        }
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
            ContentValues values=new ContentValues();values.put("cents",cents);values.put("place",where);values.put("spent_at",time.getTimeInMillis());values.put("category",category.getText().toString().trim());values.put("what",what.getText().toString().trim());
            try{SQLiteDatabase db=store.getWritableDatabase();if(e==null)db.insertOrThrow("spend",null,values);else if(db.update("spend",values,"_id=?",new String[]{Long.toString(e.id)})!=1)throw new android.database.SQLException("Entry missing");}
            catch(android.database.SQLException ex){Toast.makeText(this,"Could not save expenditure",Toast.LENGTH_LONG).show();return;}dialog.dismiss();refresh();
        });
        if(e!=null)dialog.getButton(-3).setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Delete expenditure?").setMessage(e.place+" · "+amount(e.cents)).setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{try{store.getWritableDatabase().delete("spend","_id=?",new String[]{Long.toString(e.id)});dialog.dismiss();refresh();}catch(android.database.SQLException ex){Toast.makeText(this,"Could not delete expenditure",Toast.LENGTH_LONG).show();}}).show());
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);if(receiptPhoto!=null)b.putString("receiptPath",receiptPhoto.getAbsolutePath());}
    void chooseReceipt(){
        if(scanning)return;
        new AlertDialog.Builder(this).setTitle("Scan receipt").setItems(new String[]{"Take photo","Choose image"},(d,w)->{
            try{
                if(w==0){
                    File folder=new File(getCacheDir(),"receipts");if(!folder.exists()&&!folder.mkdirs())throw new java.io.IOException("Cache unavailable");
                    File[] stale=folder.listFiles();if(stale!=null)for(File f:stale)f.delete();
                    receiptPhoto=File.createTempFile("receipt-",".jpg",folder);
                    Uri uri=FileProvider.getUriForFile(this,getPackageName()+".receipts",receiptPhoto);
                    Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);i.putExtra(MediaStore.EXTRA_OUTPUT,uri);i.setClipData(ClipData.newRawUri("Receipt",uri));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);startActivityForResult(i,CAMERA);
                }else{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("image/*");startActivityForResult(i,GALLERY);}
            }catch(Exception ex){clearPhoto();Toast.makeText(this,"Could not open camera or image picker",Toast.LENGTH_LONG).show();}
        }).show();
    }
    void clearPhoto(){if(receiptPhoto!=null){receiptPhoto.delete();receiptPhoto=null;}}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(SpendData.handles(request)){if(result==RESULT_OK&&data!=null&&data.getData()!=null)new SpendData(this).handle(request,data.getData());return;}if(request!=CAMERA&&request!=GALLERY)return;
        if(result!=RESULT_OK){clearPhoto();return;}
        Uri uri=request==CAMERA&&receiptPhoto!=null?Uri.fromFile(receiptPhoto):data==null?null:data.getData();
        if(uri==null){clearPhoto();return;}
        scanning=true;Toast.makeText(this,"Reading receipt…",Toast.LENGTH_SHORT).show();
        TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try{
            InputImage image=InputImage.fromFilePath(this,uri);
            recognizer.process(image).addOnSuccessListener(resultText->{if(!isFinishing()&&!isDestroyed())edit(null,ReceiptParser.parse(resultText.getText()));})
                .addOnFailureListener(ex->{if(!isFinishing()&&!isDestroyed()){Toast.makeText(this,"Could not read receipt. Enter details manually.",Toast.LENGTH_LONG).show();edit(null);}})
                .addOnCompleteListener(task->{recognizer.close();scanning=false;clearPhoto();});
        }catch(Exception ex){recognizer.close();scanning=false;clearPhoto();Toast.makeText(this,"Could not open receipt image",Toast.LENGTH_LONG).show();edit(null);}
    }
    void showStats(){
        LinearLayout body=column();body.setPadding(dp(20),dp(8),dp(20),dp(12));
        Spinner period=new Spinner(this);period.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"This month","This week","This year","All time"}));body.addView(period);
        LinearLayout content=column();body.addView(content);
        period.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> p){}
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){
                Calendar from=Calendar.getInstance();from.set(Calendar.HOUR_OF_DAY,0);from.set(Calendar.MINUTE,0);from.set(Calendar.SECOND,0);from.set(Calendar.MILLISECOND,0);
                if(pos==0)from.set(Calendar.DAY_OF_MONTH,1);else if(pos==1){int shift=(from.get(Calendar.DAY_OF_WEEK)+5)%7;from.add(Calendar.DAY_OF_MONTH,-shift);}else if(pos==2)from.set(Calendar.DAY_OF_YEAR,1);
                long start=pos==3?Long.MIN_VALUE:from.getTimeInMillis();long now=System.currentTimeMillis();
                BigDecimal sum=BigDecimal.ZERO;int count=0;Map<String,BigDecimal> totals=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                for(Entry e:entries){if(e.when<start||(pos!=3&&e.when>now))continue;BigDecimal a=BigDecimal.valueOf(e.cents,2);sum=sum.add(a);count++;totals.merge(e.category.isEmpty()?"Uncategorised":e.category,a,BigDecimal::add);}
                content.removeAllViews();content.addView(text("Total spent",14,MUTED));content.addView(text(money.format(sum),30,INK));content.addView(text(count+" transactions",14,MUTED));content.addView(text("By category",20,INK));
                List<Map.Entry<String,BigDecimal>> sorted=new ArrayList<>(totals.entrySet());sorted.sort((a,b)->b.getValue().compareTo(a.getValue()));
                if(sorted.isEmpty())content.addView(text("No spending in this period.",15,MUTED));
                for(Map.Entry<String,BigDecimal> item:sorted){LinearLayout row=new LinearLayout(MainActivity.this);row.setPadding(0,dp(10),0,0);row.addView(text(item.getKey(),16,INK),new LinearLayout.LayoutParams(0,-2,1));row.addView(text(money.format(item.getValue()),16,INK));content.addView(row);
                    ProgressBar bar=new ProgressBar(MainActivity.this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(1000);bar.setProgress(sum.signum()==0?0:item.getValue().multiply(BigDecimal.valueOf(1000)).divide(sum,0,java.math.RoundingMode.HALF_UP).intValue());content.addView(bar,new LinearLayout.LayoutParams(-1,dp(10)));
                }
            }
        });
        ScrollView scroll=new ScrollView(this);scroll.addView(body);new AlertDialog.Builder(this).setTitle("Spending stats").setView(scroll).setPositiveButton("Close",null).show();
    }
    class History extends BaseAdapter {
        public int getCount(){return entries.size();}public Object getItem(int p){return entries.get(p);}public long getItemId(int p){return entries.get(p).id;}public boolean hasStableIds(){return true;}
        public View getView(int pos,View old,ViewGroup parent){Entry e=entries.get(pos);LinearLayout row=new LinearLayout(MainActivity.this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(14),dp(12),dp(14),dp(12));row.setBackground(bg(PANEL));LinearLayout left=column();left.addView(text(e.place,17,INK));if(!e.what.isEmpty())left.addView(text(e.what,14,INK));left.addView(text(date(e.when)+(e.category.isEmpty()?"":" · "+e.category),12,MUTED));row.addView(left,new LinearLayout.LayoutParams(0,-2,1));TextView value=text(amount(e.cents),18,INK);value.setTypeface(null,Typeface.BOLD);value.setPadding(dp(8),0,0,0);row.addView(value);return row;}
    }
    @Override protected void onDestroy(){if(store!=null)store.close();super.onDestroy();}
}
