package nz.co.fordwalls.fwspend;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.text.InputType;
import android.widget.*;
import java.math.*;
import java.time.*;
import java.util.*;

final class SpendLimits {
    final MainActivity a;LinearLayout content;
    static final String[] PERIODS={"Weekly (Monday–Sunday)","Monthly (calendar month)"};
    SpendLimits(MainActivity a){this.a=a;}
    static String key(String s){return LimitMath.key(s);}
    static void createTable(SQLiteDatabase db){db.execSQL("CREATE TABLE IF NOT EXISTS spend_limits(category TEXT NOT NULL, period INTEGER NOT NULL CHECK(period IN (0,1)), cents INTEGER NOT NULL CHECK(cents>0), PRIMARY KEY(category,period))");}
    static class Limit{String category;int period;long cents;Limit(String c,int p,long n){category=c;period=p;cents=n;}}
    List<Limit> items(){List<Limit> out=new ArrayList<>();try(Cursor c=a.store.getReadableDatabase().query("spend_limits",new String[]{"category","period","cents"},null,null,null,null,"category ASC,period ASC")){while(c.moveToNext())out.add(new Limit(c.getString(0),c.getInt(1),c.getLong(2)));}return out;}
    String display(String k){for(String c:MainActivity.CATEGORIES)if(key(c).equals(k))return c;for(MainActivity.Entry e:a.entries)if(key(e.category).equals(k))return e.category;return k.equals("uncategorised")?"Uncategorised":k;}
    void show(){
        LinearLayout root=a.column();root.setPadding(a.dp(18),a.dp(8),a.dp(18),a.dp(14));root.addView(a.text("Optional targets, not restrictions. Only actual recorded payments count, including imported personal fuel. Weekly and monthly limits are independent.",14,a.MUTED));
        Button add=a.button("+ Add category limit",true);a.wide(root,add);add.setOnClickListener(v->edit(null));content=a.column();root.addView(content);render();ScrollView scroll=new ScrollView(a);scroll.addView(root);new AlertDialog.Builder(a).setTitle("Spending limits").setView(scroll).setPositiveButton("Close",null).show();
    }
    void render(){
        content.removeAllViews();List<Limit> limits=items();if(limits.isEmpty()){a.gap(content,12);content.addView(a.text("No spending limits set.",16,a.MUTED));return;}
        ZoneId zone=ZoneId.systemDefault();LocalDate today=LocalDate.now(zone);long now=System.currentTimeMillis();
        for(Limit l:limits){
            long start=LimitMath.start(today,l.period).atStartOfDay(zone).toInstant().toEpochMilli();
            BigDecimal spent=BigDecimal.ZERO,limit=BigDecimal.valueOf(l.cents,2);
            for(MainActivity.Entry e:a.entries)if(e.when>=start&&e.when<=now&&key(e.category.trim().isEmpty()?"uncategorised":e.category).equals(l.category))spent=spent.add(BigDecimal.valueOf(e.cents,2));
            BigDecimal remaining=limit.subtract(spent),percent=LimitMath.usedPercent(spent,limit);
            int color=remaining.signum()<0?0xffffa4a4:percent.compareTo(BigDecimal.valueOf(80))>=0?0xffffcd91:a.ACCENT;
            LinearLayout card=a.column();card.setPadding(a.dp(12),a.dp(12),a.dp(12),a.dp(10));card.setBackground(a.surface(a.PANEL,a.BG,a.EDGE,16));
            card.addView(a.bold(display(l.category)+" · "+(l.period==0?"Weekly":"Monthly"),17,a.INK));card.addView(a.text(a.money.format(spent)+" / "+a.money.format(limit)+" · "+percent.stripTrailingZeros().toPlainString()+"%",15,color));
            ProgressBar bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(1000);bar.setProgress(percent.multiply(BigDecimal.TEN).min(BigDecimal.valueOf(1000)).intValue());bar.setProgressTintList(android.content.res.ColorStateList.valueOf(color));bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(a.EDGE));card.addView(bar);
            card.addView(a.text(a.money.format(remaining.abs())+(remaining.signum()<0?" over limit":" remaining"),14,color));Button edit=a.button("Edit limit",false);a.wide(card,edit);edit.setOnClickListener(v->edit(l));a.wide(content,card);
        }
    }
    void edit(Limit existing){
        LinearLayout form=a.column();form.setPadding(a.dp(18),a.dp(4),a.dp(18),a.dp(12));TreeSet<String> cats=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);cats.addAll(Arrays.asList(MainActivity.CATEGORIES));cats.add("Uncategorised");for(MainActivity.Entry e:a.entries)if(!e.category.trim().isEmpty()&&e.category.length()<=200)cats.add(e.category.trim());if(existing!=null)cats.add(display(existing.category));
        AutoCompleteTextView category=new AutoCompleteTextView(a);category.setSingleLine(true);category.setHint("Choose or type category");category.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_dropdown_item_1line,new ArrayList<>(cats)));a.field(category);a.label(form,"CATEGORY",category);Button choose=a.button("Choose category",false);a.wide(form,choose);choose.setOnClickListener(v->{String[] options=cats.toArray(new String[0]);new AlertDialog.Builder(a).setTitle("Category").setItems(options,(d,n)->category.setText(options[n],false)).setNegativeButton("Cancel",null).show();});
        Spinner period=new Spinner(a);period.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_spinner_dropdown_item,PERIODS));a.label(form,"REPEATING PERIOD",period);
        EditText cost=new EditText(a);cost.setSingleLine(true);cost.setHint("0.00");cost.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);a.field(cost);a.label(form,"LIMIT · NZD",cost);
        if(existing!=null){category.setText(display(existing.category),false);period.setSelection(existing.period);cost.setText(BigDecimal.valueOf(existing.cents,2).toPlainString());}
        ScrollView scroll=new ScrollView(a);scroll.addView(form);AlertDialog.Builder builder=new AlertDialog.Builder(a).setTitle(existing==null?"Add spending limit":"Edit spending limit").setView(scroll).setPositiveButton("Save",null).setNegativeButton("Cancel",null);if(existing!=null)builder.setNeutralButton("Remove",null);AlertDialog dialog=builder.create();dialog.show();
        dialog.getButton(-1).setOnClickListener(v->{String cat=key(category.getText().toString());if(cat.isEmpty()||cat.length()>200||cat.indexOf(0)>=0){category.setError("Enter a category");return;}long cents;try{String raw=cost.getText().toString().trim().replace(',','.');if(!raw.matches("[0-9]+(\\.[0-9]{1,2})?|\\.[0-9]{1,2}"))throw new IllegalArgumentException();cents=new BigDecimal(raw).movePointRight(2).longValueExact();if(cents<=0)throw new IllegalArgumentException();}catch(Exception e){cost.setError("Enter a positive amount");return;}
            int pos=period.getSelectedItemPosition();SQLiteDatabase db=a.store.getWritableDatabase();db.beginTransaction();boolean ok=false;try{if(existing!=null)db.delete("spend_limits","category=? AND period=?",new String[]{existing.category,Integer.toString(existing.period)});ContentValues cv=new ContentValues();cv.put("category",cat);cv.put("period",pos);cv.put("cents",cents);db.insertOrThrow("spend_limits",null,cv);db.setTransactionSuccessful();ok=true;}catch(Exception e){Toast.makeText(a,"A limit for this category and period may already exist.",Toast.LENGTH_LONG).show();}finally{db.endTransaction();}if(ok){dialog.dismiss();render();}
        });
        if(existing!=null)dialog.getButton(-3).setOnClickListener(v->new AlertDialog.Builder(a).setTitle("Remove this spending limit?").setMessage("Recorded expenses will not change.").setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->{a.store.getWritableDatabase().delete("spend_limits","category=? AND period=?",new String[]{existing.category,Integer.toString(existing.period)});dialog.dismiss();render();}).show());
        dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }
}
