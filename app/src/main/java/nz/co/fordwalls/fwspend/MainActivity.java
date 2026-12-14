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
    int BG=0xff101923,PANEL=0xff192b3d,INK=0xfff3f7fc,MUTED=0xffafc0d2,BLUE=0xff2466be,ACCENT=0xff86c2ff,EDGE=0xff36516d;
    android.content.SharedPreferences prefs; TextView totalLabel,summary; SpendUpdater updater; FuelLink fuelLink;
    static final String[] PERIODS={"This month","This week","This year","All time"};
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
        Store(Context c){super(c,"spend.db",null,6);}
        public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE spend (_id INTEGER PRIMARY KEY AUTOINCREMENT, cents INTEGER NOT NULL CHECK(cents > 0), place TEXT NOT NULL, spent_at INTEGER NOT NULL, category TEXT NOT NULL DEFAULT '', what TEXT NOT NULL DEFAULT '', fuel_source TEXT NOT NULL DEFAULT '')");Planner.createTable(d);FuelLink.createTables(d);SpendLimits.createTable(d);}
        public void onUpgrade(SQLiteDatabase d,int oldV,int newV){if(oldV<2)d.execSQL("ALTER TABLE spend ADD COLUMN category TEXT NOT NULL DEFAULT ''");if(oldV<3)Planner.createTable(d);if(oldV<4)d.execSQL("ALTER TABLE spend ADD COLUMN what TEXT NOT NULL DEFAULT ''");if(oldV<5){d.execSQL("ALTER TABLE spend ADD COLUMN fuel_source TEXT NOT NULL DEFAULT ''");FuelLink.createTables(d);}if(oldV<6)SpendLimits.createTable(d);}
    }
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    GradientDrawable bg(int color){return surface(color,color,0,16);}
    GradientDrawable surface(int top,int bottom,int edge,int radius){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{top,bottom});d.setCornerRadius(dp(radius));if(edge!=0)d.setStroke(dp(1),edge);return d;}
    void gap(LinearLayout l,int height){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(height)));}
    void wide(LinearLayout l,View v){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);l.addView(v,lp);}
    void weight(LinearLayout l,View v){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(l.getChildCount()>0)lp.leftMargin=dp(8);l.addView(v,lp);}
    void styleButton(Button b,boolean primary){b.setAllCaps(false);b.setTextSize(14);b.setTypeface(null,Typeface.BOLD);b.setTextColor(primary?0xffffffff:ACCENT);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(10),dp(8),dp(10),dp(8));b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),surface(primary?BLUE:PANEL,primary?BLUE:BG,primary?ACCENT:EDGE,16),null));}
    Button button(String title,boolean primary){Button b=new Button(this);b.setText(title);styleButton(b,primary);return b;}
    void field(EditText e){e.setTextColor(INK);e.setHintTextColor(MUTED);e.setTextSize(17);e.setMinHeight(dp(48));e.setPadding(dp(13),dp(8),dp(13),dp(8));e.setBackground(surface(BG,BG,EDGE,12));}
    void label(LinearLayout form,String name,View field){gap(form,6);form.addView(bold(name,12,MUTED));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(4);form.addView(field,lp);}
    TextView bold(String s,int size,int color){TextView t=text(s,size,color);t.setTypeface(null,Typeface.BOLD);return t;}
    void palette(int mode){if(mode==1){BG=0xff191319;PANEL=0xff30212b;BLUE=0xffa52b43;ACCENT=0xffff9aaa;EDGE=0xff65404c;MUTED=0xffd1b6c0;}else if(mode==2){BG=0xff14171a;PANEL=0xff24292e;BLUE=0xff495868;ACCENT=0xffc3d1df;EDGE=0xff4a555f;MUTED=0xffb8c1cb;}}
    int period(){return Math.max(0,Math.min(3,prefs.getInt("dashboardPeriod",3)));}
    long periodStart(int pos){Calendar from=Calendar.getInstance();from.set(Calendar.HOUR_OF_DAY,0);from.set(Calendar.MINUTE,0);from.set(Calendar.SECOND,0);from.set(Calendar.MILLISECOND,0);if(pos==0)from.set(Calendar.DAY_OF_MONTH,1);else if(pos==1)from.add(Calendar.DAY_OF_MONTH,-((from.get(Calendar.DAY_OF_WEEK)+5)%7));else if(pos==2)from.set(Calendar.DAY_OF_YEAR,1);return pos==3?Long.MIN_VALUE:from.getTimeInMillis();}
    void dashboard(){int pos=period();long start=periodStart(pos),now=System.currentTimeMillis();BigDecimal sum=BigDecimal.ZERO;int count=0;for(Entry e:entries){if(e.when<start||(pos!=3&&e.when>now))continue;sum=sum.add(BigDecimal.valueOf(e.cents,2));count++;}totalLabel.setText(PERIODS[pos]+" · NZD");total.setText(money.format(sum));summary.setText(count+" recorded "+(count==1?"payment":"payments")+" · tap to change period");}
    void selectPeriod(){new AlertDialog.Builder(this).setTitle("Dashboard total").setSingleChoiceItems(PERIODS,period(),(d,n)->{prefs.edit().putInt("dashboardPeriod",n).apply();dashboard();d.dismiss();}).setNegativeButton("Cancel",null).show();}
    void settings(){LinearLayout body=column();body.setPadding(dp(18),dp(4),dp(18),dp(16));body.addView(bold("Appearance",16,ACCENT));Button theme=button("Theme · "+new String[]{"Falcon Blue","Mustang Red","Graphite"}[Math.max(0,Math.min(2,prefs.getInt("theme",0)))],false);wide(body,theme);Button periodButton=button("Dashboard period · "+PERIODS[period()],false);wide(body,periodButton);
        gap(body,16);body.addView(bold("Planning & alerts",16,ACCENT));Button limits=button("Category spending limits",false),reminders=button("Bill reminders · "+BillReminder.status(this),false);wide(body,limits);wide(body,reminders);gap(body,16);body.addView(bold("Your data",16,ACCENT));body.addView(text("Spending and plans stay on this device. Exported files are not encrypted.",14,MUTED));Button backup=button("Backup, restore and CSV export",false);wide(body,backup);
        gap(body,16);body.addView(bold("FW integrations",16,ACCENT));body.addView(text(fuelLink.summary(),14,MUTED));Button fuel=button("FW Fuel · choose vehicles",false);wide(body,fuel);Button sync=button("Sync selected fuel now",false);wide(body,sync);gap(body,16);body.addView(bold("App updates",16,ACCENT));body.addView(text("Installed version "+BuildConfig.VERSION_NAME+" · Signed APK",14,MUTED));Button update=button("Check for updates",true);wide(body,update);gap(body,12);body.addView(text("FORD WALLS / SOFTWARE · FW SPEND",11,MUTED));
        ScrollView scroll=new ScrollView(this);scroll.addView(body);AlertDialog d=new AlertDialog.Builder(this).setTitle("Settings").setView(scroll).setPositiveButton("Done",null).create();d.show();
        theme.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Choose FW theme").setSingleChoiceItems(new String[]{"Falcon Blue","Mustang Red","Graphite"},prefs.getInt("theme",0),(x,n)->{x.dismiss();d.dismiss();prefs.edit().putInt("theme",n).apply();recreate();}).setNegativeButton("Cancel",null).show());periodButton.setOnClickListener(v->{d.dismiss();selectPeriod();});backup.setOnClickListener(v->{d.dismiss();new SpendData(this).show();});limits.setOnClickListener(v->{d.dismiss();new SpendLimits(this).show();});reminders.setOnClickListener(v->{d.dismiss();BillReminder.settings(this);});update.setOnClickListener(v->{d.dismiss();updater.check();});fuel.setOnClickListener(v->{d.dismiss();fuelLink.choose();});sync.setOnClickListener(v->{d.dismiss();fuelLink.sync(true);});
    }
    String amount(long c){return money.format(BigDecimal.valueOf(c,2));}
    String date(long t){return DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(new Date(t));}
    @Override public void onCreate(Bundle b){
        prefs=getSharedPreferences("fw_spend_settings",MODE_PRIVATE);int mode=Math.max(0,Math.min(2,prefs.getInt("theme",0)));setTheme(mode==1?R.style.AppTheme_Red:mode==2?R.style.AppTheme_Graphite:R.style.AppTheme);palette(mode);super.onCreate(b);store=new Store(this);updater=new SpendUpdater(this);fuelLink=new FuelLink(this);if(b!=null && b.getString("receiptPath")!=null)receiptPhoto=new File(b.getString("receiptPath"));
        LinearLayout root=column();root.setBackground(surface(PANEL,BG,0,0));
        root.setPadding(dp(16),dp(12),dp(16),dp(12));
        if(android.os.Build.VERSION.SDK_INT>=35) root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets bars=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(dp(16)+bars.left,dp(12)+bars.top,dp(16)+bars.right,dp(12)+bars.bottom);return i;});
        LinearLayout mast=new LinearLayout(this);mast.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.fw_spend);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);logo.setBackground(bg(PANEL));logo.setClipToOutline(true);mast.addView(logo,new LinearLayout.LayoutParams(dp(46),dp(46)));
        LinearLayout brand=column();brand.setPadding(dp(10),0,0,0);brand.addView(bold("FW SPEND",22,INK));brand.addView(text("FORD WALLS / PERSONAL FINANCE",10,ACCENT));mast.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        ImageButton gear=new ImageButton(this);gear.setImageResource(R.drawable.ic_settings);gear.setColorFilter(ACCENT);gear.setContentDescription("Settings");gear.setBackground(surface(PANEL,BG,EDGE,14));gear.setPadding(dp(11),dp(11),dp(11),dp(11));mast.addView(gear,new LinearLayout.LayoutParams(dp(48),dp(48)));gear.setOnClickListener(v->settings());root.addView(mast);
        LinearLayout panel=column();panel.setPadding(dp(18),dp(14),dp(18),dp(14));panel.setBackground(surface(PANEL,BG,EDGE,22));totalLabel=bold("",13,ACCENT);panel.addView(totalLabel);total=bold("",34,INK);panel.addView(total);summary=text("",12,MUTED);panel.addView(summary);
        panel.setOnClickListener(v->selectPeriod());LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,-2);pp.topMargin=dp(14);pp.bottomMargin=dp(12);root.addView(panel,pp);
        LinearLayout addRow=new LinearLayout(this);Button add=button("+ Add expenditure",true),quick=button("Quick add",false);add.setTextSize(17);addRow.addView(add,new LinearLayout.LayoutParams(0,dp(54),2));weight(addRow,quick);root.addView(addRow);add.setOnClickListener(v->edit(null));quick.setOnClickListener(v->new QuickEntry(this).show());
        LinearLayout actions=new LinearLayout(this);Button scan=button("Scan receipt",false),stats=button("Stats",false),plan=button("Plan",false);weight(actions,scan);weight(actions,stats);weight(actions,plan);wide(root,actions);
        plan.setOnClickListener(v->new Planner(this).show());scan.setOnClickListener(v->chooseReceipt());stats.setOnClickListener(v->showStats());TextView h=bold("Spending history",18,INK);h.setPadding(0,dp(18),0,dp(8));root.addView(h);
        FrameLayout frame=new FrameLayout(this);ListView list=new ListView(this);list.setDivider(new android.graphics.drawable.ColorDrawable(BG));list.setDividerHeight(dp(6));adapter=new History();list.setAdapter(adapter);list.setOnItemClickListener((p,v,pos,id)->edit(entries.get(pos)));frame.addView(list,new FrameLayout.LayoutParams(-1,-1));
        TextView empty=text("No expenditure recorded yet.",16,MUTED);empty.setGravity(Gravity.CENTER);frame.addView(empty,new FrameLayout.LayoutParams(-1,-1));list.setEmptyView(empty);root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);root.requestApplyInsets();refresh();
    }
    void refresh(){
        entries.clear();
        try(Cursor c=store.getReadableDatabase().query("spend",new String[]{"_id","cents","place","spent_at","category","what"},null,null,null,null,"spent_at DESC, _id DESC")){
            while(c.moveToNext()){Entry e=new Entry(c.getLong(0),c.getLong(1),c.getString(2),c.getLong(3),c.getString(4),c.getString(5));entries.add(e);}
        }dashboard();adapter.notifyDataSetChanged();
    }
    void edit(Entry e){edit(e,null);}
    void edit(Entry e,ReceiptParser.Result receipt){edit(e,receipt,null);}
    void edit(Entry e,ReceiptParser.Result receipt,QuickEntry.Template template){
        LinearLayout form=column();form.setPadding(dp(22),dp(4),dp(22),dp(8));
        EditText cost=new EditText(this);cost.setHint("0.00");cost.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);cost.setSingleLine(true);field(cost);cost.setTextSize(25);label(form,"AMOUNT PAID · NZD",cost);
        AutoCompleteTextView place=new AutoCompleteTextView(this);place.setThreshold(1);place.setHint("Merchant or place");TreeSet<String> merchants=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);for(Entry item:entries)merchants.add(item.place);place.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_dropdown_item_1line,new ArrayList<>(merchants)));place.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);place.setSingleLine(true);field(place);label(form,"WHERE",place);
        EditText what=new EditText(this);what.setHint("e.g. Lunch, diesel, phone charger");what.setSingleLine(true);what.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);field(what);label(form,"WHAT · OPTIONAL",what);
        AutoCompleteTextView category=new AutoCompleteTextView(this);category.setHint("Category (optional)");category.setSingleLine(true);category.setThreshold(1);
        TreeSet<String> cats=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);cats.addAll(Arrays.asList(CATEGORIES));for(Entry item:entries)if(!item.category.isEmpty())cats.add(item.category);
        category.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_dropdown_item_1line,new ArrayList<>(cats)));LinearLayout catRow=new LinearLayout(this);catRow.addView(category,new LinearLayout.LayoutParams(0,-2,1));Button choose=new Button(this);choose.setText("Choose");choose.setAllCaps(false);catRow.addView(choose);field(category);styleButton(choose,false);label(form,"CATEGORY · OPTIONAL",catRow);choose.setOnClickListener(v->{String[] options=cats.toArray(new String[0]);new AlertDialog.Builder(this).setTitle("Choose category").setItems(options,(x,n)->category.setText(options[n],false)).setNeutralButton("Clear",(x,n)->category.setText("",false)).setNegativeButton("Cancel",null).show();});category.setOnClickListener(v->category.showDropDown());
        place.setOnItemClickListener((parent,view,pos,id)->{if(category.getText().toString().trim().isEmpty()){String suggested=QuickEntry.categoryFor(entries,place.getText().toString());if(!suggested.isEmpty())category.setText(suggested,false);}});
        Calendar time=Calendar.getInstance();if(template!=null&&e==null&&receipt==null){place.setText(template.place,false);what.setText(template.what);category.setText(template.category,false);if(template.cents>0)cost.setText(BigDecimal.valueOf(template.cents,2).toPlainString());form.addView(text("Quick entry · check the amount before saving.",13,MUTED),0);}if(e!=null){cost.setText(BigDecimal.valueOf(e.cents,2).toPlainString());place.setText(e.place);what.setText(e.what);time.setTimeInMillis(e.when);category.setText(e.category,false);}
        if(receipt!=null){if(receipt.amount!=null)cost.setText(receipt.amount);if(receipt.merchant!=null)place.setText(receipt.merchant);
            if(receipt.date!=null)time.set(receipt.date.getYear(),receipt.date.getMonthValue()-1,receipt.date.getDayOfMonth());
            if(receipt.time!=null){time.set(Calendar.HOUR_OF_DAY,receipt.time.getHour());time.set(Calendar.MINUTE,receipt.time.getMinute());}
            if(receipt.merchant!=null&&category.getText().toString().isEmpty())category.setText(QuickEntry.categoryFor(entries,receipt.merchant),false);
            form.addView(text("Check all receipt details. Missing date or time defaults to now.",13,MUTED),0);
        }
        if(e!=null){Button favourite=button("Save as quick-entry favourite",false);wide(form,favourite);favourite.setOnClickListener(v->new QuickEntry(this).pin(new QuickEntry.Template(e.place,e.what,e.category,e.cents)));}
        Button day=button("",false),clock=button("",false);LinearLayout timing=new LinearLayout(this);weight(timing,day);weight(timing,clock);label(form,"DATE AND TIME",timing);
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
        super.onActivityResult(request,result,data);if(request==SpendUpdater.PERMISSION){updater.permissionResult();return;}if(SpendData.handles(request)){if(result==RESULT_OK&&data!=null&&data.getData()!=null)new SpendData(this).handle(request,data.getData());return;}if(request!=CAMERA&&request!=GALLERY)return;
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
        Spinner period=new Spinner(this);period.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,PERIODS));body.addView(period);period.setSelection(period());
        Button trends=button("Spending trend graphs",false);wide(body,trends);trends.setOnClickListener(v->new SpendTrends(this).show());Button limits=button("Category limits",false);wide(body,limits);limits.setOnClickListener(v->new SpendLimits(this).show());LinearLayout content=column();body.addView(content);
        period.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> p){}
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){
                Calendar from=Calendar.getInstance();from.set(Calendar.HOUR_OF_DAY,0);from.set(Calendar.MINUTE,0);from.set(Calendar.SECOND,0);from.set(Calendar.MILLISECOND,0);
                if(pos==0)from.set(Calendar.DAY_OF_MONTH,1);else if(pos==1){int shift=(from.get(Calendar.DAY_OF_WEEK)+5)%7;from.add(Calendar.DAY_OF_MONTH,-shift);}else if(pos==2)from.set(Calendar.DAY_OF_YEAR,1);
                long start=pos==3?Long.MIN_VALUE:from.getTimeInMillis();long now=System.currentTimeMillis();
                BigDecimal sum=BigDecimal.ZERO;int count=0;Map<String,BigDecimal> totals=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                for(Entry e:entries){if(e.when<start||(pos!=3&&e.when>now))continue;BigDecimal a=BigDecimal.valueOf(e.cents,2);sum=sum.add(a);count++;totals.merge(e.category.isEmpty()?"Uncategorised":e.category,a,BigDecimal::add);}
                content.removeAllViews();content.addView(text("Total spent",14,MUTED));content.addView(text(money.format(sum),30,INK));content.addView(text(count+" transactions",14,MUTED));new SpendTrends(MainActivity.this).comparison(content,pos,java.time.Instant.ofEpochMilli(now));content.addView(text("By category",20,INK));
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
        public View getView(int pos,View old,ViewGroup parent){Entry e=entries.get(pos);LinearLayout row=new LinearLayout(MainActivity.this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(14),dp(12),dp(14),dp(12));row.setBackground(surface(PANEL,BG,EDGE,16));LinearLayout left=column();left.addView(text(e.place,17,INK));if(!e.what.isEmpty())left.addView(text(e.what,14,INK));left.addView(text(date(e.when)+(e.category.isEmpty()?"":" · "+e.category),12,MUTED));row.addView(left,new LinearLayout.LayoutParams(0,-2,1));TextView value=text(amount(e.cents),18,ACCENT);value.setTypeface(null,Typeface.BOLD);value.setPadding(dp(8),0,0,0);row.addView(value);return row;}
    }
    @Override protected void onResume(){super.onResume();if(fuelLink!=null)fuelLink.sync(false);BillReminder.ensure(this);}
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==BillReminder.PERMISSION)BillReminder.permissionResult(this);}
    @Override protected void onDestroy(){if(store!=null)store.close();super.onDestroy();}
}
