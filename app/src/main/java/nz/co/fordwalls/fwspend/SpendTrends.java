package nz.co.fordwalls.fwspend;
import android.app.AlertDialog;
import android.widget.*;
import android.view.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.math.*;
import java.util.*;

final class SpendTrends{
    final MainActivity a;
    static final String[] MODES={"Daily · last 14 days","Weekly · last 8 weeks","Monthly · last 12 months","Yearly · last 5 years"};
    static final int[] COUNTS={14,8,12,5};
    SpendTrends(MainActivity a){this.a=a;}
    BigDecimal sum(long from,long until){BigDecimal n=BigDecimal.ZERO;for(MainActivity.Entry e:a.entries)if(e.when>=from&&e.when<until)n=n.add(BigDecimal.valueOf(e.cents,2));return n;}
    void comparison(LinearLayout body,int pos,Instant now){
        if(pos==3)return;
        ZoneId zone=ZoneId.systemDefault();LocalDate date=now.atZone(zone).toLocalDate(),start=SpendMath.start(date,pos),previous=SpendMath.previous(start,pos);
        long currentStart=SpendMath.boundary(start,zone),previousStart=SpendMath.boundary(previous,zone);
        BigDecimal current=sum(currentStart,now.toEpochMilli()+1),last=sum(previousStart,currentStart);
        a.gap(body,12);body.addView(a.bold("Previous period",16,a.ACCENT));body.addView(a.text("Previous full "+(pos==0?"month":pos==1?"week":"year")+": "+a.money.format(last),15,a.INK));
        BigDecimal diff=current.subtract(last);String word=diff.signum()>0?"more":diff.signum()<0?"less":"the same";
        body.addView(a.text(diff.signum()==0?"Same total so far":a.money.format(diff.abs())+" "+word+" so far",14,a.MUTED));body.addView(a.text("Current period to date versus the complete previous period.",12,a.MUTED));a.gap(body,12);
    }
    void show(){
        LinearLayout root=a.column();root.setPadding(a.dp(18),a.dp(6),a.dp(18),a.dp(14));
        Spinner choose=new Spinner(a);choose.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_spinner_dropdown_item,MODES));root.addView(choose);
        LinearLayout content=a.column();root.addView(content);
        choose.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int pos,long id){render(content,pos);}});
        choose.setSelection(2);render(content,2);
        ScrollView sc=new ScrollView(a);sc.addView(root);new AlertDialog.Builder(a).setTitle("Spending trends").setView(sc).setPositiveButton("Close",null).show();
    }
    void render(LinearLayout body,int mode){
        body.removeAllViews();ZoneId zone=ZoneId.systemDefault();Instant now=Instant.now();LocalDate today=now.atZone(zone).toLocalDate(),last=SpendMath.bucket(today,mode),first=SpendMath.shift(last,mode,1-COUNTS[mode]);
        LinkedHashMap<LocalDate,BigDecimal> buckets=new LinkedHashMap<>();
        for(int i=0;i<COUNTS[mode];i++)buckets.put(SpendMath.shift(first,mode,i),BigDecimal.ZERO);
        for(MainActivity.Entry e:a.entries){if(e.when>now.toEpochMilli())continue;LocalDate b=SpendMath.bucket(Instant.ofEpochMilli(e.when).atZone(zone).toLocalDate(),mode);if(buckets.containsKey(b))buckets.put(b,buckets.get(b).add(BigDecimal.valueOf(e.cents,2)));}
        BigDecimal max=BigDecimal.ZERO,total=BigDecimal.ZERO;for(BigDecimal n:buckets.values()){max=max.max(n);total=total.add(n);}
        a.gap(body,10);body.addView(a.text("Total in displayed intervals",13,a.MUTED));body.addView(a.bold(a.money.format(total),28,a.INK));body.addView(a.text("Local calendar periods · current interval to date · only recorded expenditure",12,a.MUTED));
        DateTimeFormatter fmt=DateTimeFormatter.ofPattern(mode==0?"EEE d MMM":mode==1?"d MMM yy":mode==2?"MMM yyyy":"yyyy",Locale.getDefault());
        for(Map.Entry<LocalDate,BigDecimal> b:buckets.entrySet()){
            a.gap(body,8);LinearLayout row=new LinearLayout(a);row.addView(a.text((mode==1?"Week of ":"")+fmt.format(b.getKey())+(b.getKey().equals(last)?" · current":""),13,a.MUTED),new LinearLayout.LayoutParams(0,-2,1));row.addView(a.bold(a.money.format(b.getValue()),14,a.INK));body.addView(row);
            ProgressBar bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(1000);bar.setProgress(max.signum()==0?0:b.getValue().multiply(BigDecimal.valueOf(1000)).divide(max,0,RoundingMode.HALF_UP).intValue());bar.setProgressTintList(android.content.res.ColorStateList.valueOf(a.ACCENT));bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(a.EDGE));bar.setContentDescription(fmt.format(b.getKey())+" "+a.money.format(b.getValue()));body.addView(bar,new LinearLayout.LayoutParams(-1,a.dp(15)));
        }
    }
}
