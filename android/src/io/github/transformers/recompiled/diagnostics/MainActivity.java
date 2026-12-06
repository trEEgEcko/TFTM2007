package io.github.transformers.recompiled.diagnostics;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.RadioGroup;
import android.widget.RadioButton;
import android.database.Cursor;
import android.provider.OpenableColumns;
import java.util.List;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/** Game launcher. Imported originals remain read-only; settings use the private game copy. */
public final class MainActivity extends Activity {
    private static final int PICK_IMAGE=10,PICK_ASSETS=11,PICK_DRIVER=12,PICK_SAVE=13,EXPORT_SAVE=14,EXPORT_LOG=15;
    private TextView saveStatus;
    private static final int INK=0xFFF0F4F8,MUTED=0xFF9BAABB,ACCENT=0xFFE6AB59;
    private static final int[] SCALES={50,67,100},WIDTHS={640,858,1280},HEIGHTS={360,482,720};
    private static final String[] ASPECTS={"16:9  ·  Original","Match screen","21:9  ·  Ultrawide","32:9  ·  Super ultrawide"};
    private static final int[] ASPECT_WIDTHS={1280,0,1680,2560};
    private TextView aspect;
    private final ArrayList<TextView> tabButtons=new ArrayList<>();
    private final ArrayList<View> tabPages=new ArrayList<>();
    private final ArrayList<String> tabIcons=new ArrayList<>();
    private static final String[] RESOLUTIONS={"360p  ·  640 × 360","480p  ·  858 × 482","720p  ·  1280 × 720"};
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ExecutorService cancellationWorker=Executors.newSingleThreadExecutor();
    private final ArrayList<View> options=new ArrayList<>();
    private volatile AssetImporter importer;
    private boolean busy,ready,syncing;
    private SharedPreferences preferences;
    private TextView state,message,exeState,dataState,resolution;
    private Button play,choose,chooseAssets,cancelImport;
    private ProgressBar progress;
    private RadioGroup driverChoices;
    private TextView driverStatus;
    private Button addDriver;
    private final ArrayList<View> driverOptions=new ArrayList<>();
    private Switch highRes,bloom,shadows,motionBlur,showFps;

    @Override protected void attachBaseContext(android.content.Context base){
        android.content.res.Configuration english=new android.content.res.Configuration(base.getResources().getConfiguration());
        english.setLocale(java.util.Locale.ENGLISH);english.setLayoutDirection(java.util.Locale.ENGLISH);
        super.attachBaseContext(base.createConfigurationContext(english));
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);preferences=getSharedPreferences("graphics",MODE_PRIVATE);
        getWindow().setStatusBarColor(0xFF0C121B);getWindow().setNavigationBarColor(0xFF0C121B);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.HORIZONTAL);
        root.setPadding(dp(20),dp(14),dp(20),dp(14));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xFF182536,0xFF0C121B,0xFF14202B}));
        LinearLayout rail=new LinearLayout(this);rail.setOrientation(LinearLayout.VERTICAL);
        LinearLayout banner=new LinearLayout(this);banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setPadding(dp(12),dp(12),dp(12),dp(12));
        banner.setBackground(background(0xFF182839,0xFF455361));
        ImageView emblem=new ImageView(this);emblem.setImageDrawable(gameLogo());
        emblem.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams emblemSize=new LinearLayout.LayoutParams(dp(40),dp(40));emblemSize.rightMargin=dp(10);
        banner.addView(emblem,emblemSize);
        TextView brand=text("Transformers : The Game",16,INK);brand.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        brand.setLineSpacing(dp(2),1f);
        banner.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        margin(rail,banner,0,0,0,14);
        final android.widget.FrameLayout pages=new android.widget.FrameLayout(this);
        LinearLayout playPage=newPage(pages),graphicsPage=newPage(pages),driverPage=newPage(pages),displayPage=newPage(pages),savePage=newPage(pages);
        addTab(rail,"Play","play_arrow",0);addTab(rail,"Graphics","tune",1);addTab(rail,"GPU Driver","memory",2);
        addTab(rail,"Display","display_settings",3);addTab(rail,"Save Data","folder_open",4);

        LinearLayout playRow=new LinearLayout(this);playRow.setOrientation(LinearLayout.HORIZONTAL);playRow.setBaselineAligned(false);
        playPage.addView(playRow,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout hero=columnCard(playRow,true);
        section(hero,"PLAY","play_arrow");
        state=text("Preparing game...",22,INK);state.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        margin(hero,state,0,8,0,8);
        message=text("",14,MUTED);hero.addView(message);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);progress.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
        margin(hero,progress,0,12,0,4);
        play=button(hero,"PLAY GAME",true,"play_arrow",new View.OnClickListener(){
            @Override public void onClick(View view){launchGame();}
        });

        LinearLayout library=columnCard(playRow,false);section(library,"GAME FILES","folder_open");
        exeState=text("Transformers.exe",14,MUTED);decorate(exeState,"description",MUTED,20);margin(library,exeState,0,12,0,0);
        dataState=text("Game data",14,MUTED);decorate(dataState,"folder_open",MUTED,20);margin(library,dataState,0,6,0,12);
        LinearLayout importRow=new LinearLayout(this);importRow.setOrientation(LinearLayout.HORIZONTAL);
        choose=makeButton("Select EXE",false,"description",new View.OnClickListener(){@Override public void onClick(View v){
            Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);picker.setType("*/*");
            picker.addCategory(Intent.CATEGORY_OPENABLE);picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(picker,PICK_IMAGE);
        }});
        chooseAssets=makeButton("Select folder",false,"folder_open",new View.OnClickListener(){@Override public void onClick(View v){
            Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(picker,PICK_ASSETS);
        }});
        LinearLayout.LayoutParams first=new LinearLayout.LayoutParams(0,dp(48),1);first.rightMargin=dp(8);
        importRow.addView(choose,first);importRow.addView(chooseAssets,new LinearLayout.LayoutParams(0,dp(48),1));library.addView(importRow);
        cancelImport=button(library,"Cancel verification",false,"close",new View.OnClickListener(){@Override public void onClick(View v){
            cancelImport.setEnabled(false);cancellationWorker.execute(new Runnable(){@Override public void run(){
                AssetImporter current=importer;if(current!=null)current.cancel();
            }});
        }});cancelImport.setVisibility(View.GONE);

        LinearLayout graphicsRow=new LinearLayout(this);graphicsRow.setOrientation(LinearLayout.HORIZONTAL);graphicsRow.setBaselineAligned(false);
        graphicsPage.addView(graphicsRow,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout graphics=columnCard(graphicsRow,true);section(graphics,"RESOLUTION","tune");
        LinearLayout effects=columnCard(graphicsRow,false);section(effects,"EFFECTS","contrast");
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);
        TextView label=text("Internal resolution",15,INK);decorate(label,"aspect_ratio",MUTED,22);row.addView(label,new LinearLayout.LayoutParams(0,dp(56),1));label.setGravity(Gravity.CENTER_VERTICAL);
        resolution=text("",15,ACCENT);resolution.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
        row.addView(resolution,new LinearLayout.LayoutParams(-2,dp(56)));
        row.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){chooseResolution();}});
        graphics.addView(row);options.add(row);divider(graphics);
        LinearLayout aspectRow=new LinearLayout(this);aspectRow.setOrientation(LinearLayout.HORIZONTAL);aspectRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView aspectLabel=text("Aspect ratio",15,INK);decorate(aspectLabel,"aspect_ratio",MUTED,22);aspectRow.addView(aspectLabel,new LinearLayout.LayoutParams(0,dp(56),1));aspectLabel.setGravity(Gravity.CENTER_VERTICAL);
        aspect=text("",15,ACCENT);aspect.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
        aspectRow.addView(aspect,new LinearLayout.LayoutParams(-2,dp(56)));
        aspectRow.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){chooseAspect();}});
        graphics.addView(aspectRow);options.add(aspectRow);divider(graphics);updateAspect();
        highRes=toggle(effects,"High-resolution textures","Sharper textures with higher memory usage.","high_res_textures");
        bloom=toggle(effects,"Bloom","Adds a glow around bright lights.","bloom");
        shadows=toggle(effects,"Shadows","Character and environment shadows.","shadows");
        motionBlur=toggle(effects,"Motion Blur","Adds blur during fast movement.","motion_blur");
        TextView graphicsNote=text("Settings apply when the game starts.",12,MUTED);margin(graphics,graphicsNote,0,12,0,0);

        LinearLayout drivers=card(driverPage);section(drivers,"GPU DRIVER","memory");
        driverStatus=text("",14,ACCENT);margin(drivers,driverStatus,0,10,0,6);
        driverChoices=new RadioGroup(this);driverChoices.setOrientation(LinearLayout.VERTICAL);drivers.addView(driverChoices);
        addDriver=button(drivers,"Add GPU driver (.zip)",false,"add_circle",new View.OnClickListener(){public void onClick(View v){
            Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);picker.setType("*/*");picker.addCategory(Intent.CATEGORY_OPENABLE);
            picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(picker,PICK_DRIVER);
        }});
        margin(drivers,text("Driver ZIP packages for ARM64 / Adreno. Changes apply to the next game session.",12,MUTED),0,10,0,0);
        updateDrivers();

        LinearLayout display=card(displayPage);section(display,"DISPLAY","display_settings");
        showFps=toggle(display,"FPS counter","Show the game frame rate at the top center of the screen.","show_fps");

        LinearLayout saves=card(savePage);section(saves,"SAVE DATA","folder_open");
        saveStatus=text("",14,ACCENT);margin(saves,saveStatus,0,10,0,6);
        button(saves,"Import save",false,"add_circle",new View.OnClickListener(){public void onClick(View v){
            Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);picker.setType("*/*");picker.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(picker,PICK_SAVE);
        }});
        button(saves,"Export save",false,"description",new View.OnClickListener(){public void onClick(View v){exportSave();}});
        button(saves,"Export game log",false,"description",new View.OnClickListener(){public void onClick(View v){exportLog();}});
        margin(saves,text("Saves live in the app's private storage. Import a PC save (SaveGame0.Transformers_SavedGame) or export one to back it up.",12,MUTED),0,10,0,0);
        updateSaves();

        View spacer=new View(this);rail.addView(spacer,new LinearLayout.LayoutParams(1,0,1));
        TextView footer=text("Port By Sinn",11,MUTED);footer.setGravity(Gravity.CENTER);margin(rail,footer,0,10,0,0);
        root.addView(rail,new LinearLayout.LayoutParams(dp(210),-1));
        LinearLayout.LayoutParams pagesPosition=new LinearLayout.LayoutParams(0,-1,1);pagesPosition.leftMargin=dp(16);
        root.addView(pages,pagesPosition);
        selectTab(preferences.getInt("tab",0));
        setContentView(root);updateResolution();refresh();
    }

    @Override protected void onResume(){super.onResume();updateSaves();if(!busy&&importer==null)refresh();}
    private LinearLayout newPage(android.widget.FrameLayout pages){
        ScrollView scroll=new ScrollView(this);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);
        LinearLayout column=new LinearLayout(this);column.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(column,new ScrollView.LayoutParams(-1,-2));
        pages.addView(scroll,new android.widget.FrameLayout.LayoutParams(-1,-1));
        scroll.setVisibility(View.GONE);tabPages.add(scroll);return column;
    }
    private LinearLayout columnCard(LinearLayout row,boolean first){
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(18),dp(16),dp(18),dp(16));
        box.setBackground(background(0xE5121D2A,0xFF2D4052));
        LinearLayout.LayoutParams position=new LinearLayout.LayoutParams(0,-1,1);if(!first)position.leftMargin=dp(14);
        row.addView(box,position);return box;
    }
    private void addTab(LinearLayout rail,String label,String iconName,final int index){
        TextView tab=text(label,16,INK);tab.setGravity(Gravity.CENTER_VERTICAL);tab.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        tab.setPadding(dp(14),0,dp(14),0);decorate(tab,iconName,MUTED,22);
        tab.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){selectTab(index);}});
        LinearLayout.LayoutParams position=new LinearLayout.LayoutParams(-1,dp(48));position.bottomMargin=dp(8);
        rail.addView(tab,position);tabButtons.add(tab);tabIcons.add(iconName);
    }
    private void selectTab(int index){
        if(index<0||index>=tabPages.size())index=0;
        for(int i=0;i<tabPages.size();++i){
            boolean on=i==index;tabPages.get(i).setVisibility(on?View.VISIBLE:View.GONE);
            TextView tab=tabButtons.get(i);tab.setBackground(background(on?0xFF2A3A4D:0x00000000,on?ACCENT:0x00000000));
            tab.setTextColor(on?ACCENT:INK);
            tab.setCompoundDrawablesRelative(icon(tabIcons.get(i),on?ACCENT:MUTED,22),null,null,null);
        }
        preferences.edit().putInt("tab",index).apply();
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size,int color){TextView view=new TextView(this);view.setText(value);view.setTextSize(size);view.setTextColor(color);return view;}
    private void space(LinearLayout parent,int height){parent.addView(new View(this),new LinearLayout.LayoutParams(1,dp(height)));}
    private void margin(LinearLayout parent,View child,int l,int t,int r,int b){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(dp(l),dp(t),dp(r),dp(b));parent.addView(child,p);
    }
    private GradientDrawable background(int color,int stroke){GradientDrawable shape=new GradientDrawable();shape.setColor(color);shape.setCornerRadius(dp(16));shape.setStroke(dp(1),stroke);return shape;}
    private LinearLayout card(LinearLayout parent){
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(18),dp(18),dp(18),dp(18));
        box.setBackground(background(0xE5121D2A,0xFF2D4052));margin(parent,box,0,0,0,16);return box;
    }
    private Drawable gameLogo(){
        int id=getResources().getIdentifier("ic_launcher","drawable",getPackageName());
        Drawable image=getDrawable(id).mutate();image.setBounds(0,0,dp(56),dp(56));return image;
    }
    private Drawable icon(String name,int color,int size){
        int id=getResources().getIdentifier("ic_"+name,"drawable",getPackageName());
        if(id==0)throw new IllegalStateException("Missing launcher icon: "+name);
        Drawable image=getDrawable(id).mutate();image.setTint(color);image.setBounds(0,0,dp(size),dp(size));return image;
    }
    private void decorate(TextView view,String name,int color,int size){
        view.setCompoundDrawablesRelative(icon(name,color,size),null,null,null);view.setCompoundDrawablePadding(dp(8));
    }
    private void section(LinearLayout parent,String value,String name){TextView view=text(value,12,ACCENT);view.setLetterSpacing(.12f);view.setGravity(Gravity.CENTER_VERTICAL);decorate(view,name,ACCENT,24);parent.addView(view);}
    private void divider(LinearLayout parent){View line=new View(this);line.setBackgroundColor(0xFF29394A);parent.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));}
    private Button makeButton(String value,boolean primary,String name,View.OnClickListener listener){
        Button result=new Button(this);result.setText(value);result.setAllCaps(false);result.setTextSize(primary?17:13);
        result.setTypeface(Typeface.DEFAULT,Typeface.BOLD);result.setTextColor(primary?0xFF14202B:INK);
        result.setPadding(dp(10),0,dp(10),0);decorate(result,name,primary?0xFF14202B:INK,22);
        result.setBackground(background(primary?ACCENT:0xFF233447,primary?ACCENT:0xFF3A5268));
        result.setOnClickListener(listener);return result;
    }
    private Button button(LinearLayout parent,String value,boolean primary,String name,View.OnClickListener click){
        Button result=makeButton(value,primary,name,click);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(primary?56:48));
        p.topMargin=dp(14);parent.addView(result,p);return result;
    }
    private Switch toggle(LinearLayout parent,String title,String description,final String key){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(12),0,dp(12));
        LinearLayout captions=new LinearLayout(this);captions.setOrientation(LinearLayout.VERTICAL);
        String symbol=key.equals("high_res_textures")?"texture":key.equals("bloom")?"flare":key.equals("shadows")?"contrast":key.equals("motion_blur")?"blur_on":"speed";
        ImageView leading=new ImageView(this);leading.setImageDrawable(icon(symbol,MUTED,22));leading.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams leadingSize=new LinearLayout.LayoutParams(dp(24),dp(24));leadingSize.rightMargin=dp(12);row.addView(leading,leadingSize);
        captions.addView(text(title,15,INK));if(!description.isEmpty()){TextView caption=text(description,12,MUTED);caption.setPadding(0,dp(4),dp(10),0);captions.addView(caption);}
        row.addView(captions,new LinearLayout.LayoutParams(0,-2,1));
        final Switch value=new Switch(this);value.setContentDescription(title);value.setShowText(false);
        int[][] states={{android.R.attr.state_checked},{}};value.setThumbTintList(new ColorStateList(states,new int[]{ACCENT,0xFFACB9C8}));
        value.setTrackTintList(new ColorStateList(states,new int[]{0xFF78613D,0xFF3B4C5E}));
        value.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener(){@Override public void onCheckedChanged(CompoundButton b,boolean checked){
            if(!syncing)preferences.edit().putBoolean(key,checked).apply();
        }});
        row.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){value.setChecked(!value.isChecked());}});
        row.addView(value,new LinearLayout.LayoutParams(-2,dp(48)));parent.addView(row);options.add(row);options.add(value);return value;
    }
    private boolean customDriversSupported(){return android.os.Process.is64Bit()&&java.util.Arrays.asList(android.os.Build.SUPPORTED_ABIS).contains("arm64-v8a");}
    private void updateDrivers(){
        driverChoices.setOnCheckedChangeListener(null);driverChoices.removeAllViews();driverOptions.clear();
        final SharedPreferences selected=getSharedPreferences("gpu_driver",MODE_PRIVATE);
        String mode=selected.getString("mode","auto"),path=selected.getString("path","");
        List<DriverLibrary.Driver> saved=new DriverLibrary(getFilesDir()).list();
        ArrayList<String> modes=new ArrayList<>(),paths=new ArrayList<>(),labels=new ArrayList<>();
        modes.add("auto");paths.add("");labels.add("Automatic - bundled Turnip 26.2.5");
        modes.add("system");paths.add("");labels.add("System driver");
        for(DriverLibrary.Driver driver:saved){modes.add("custom");paths.add(driver.file.getAbsolutePath());labels.add(driver.label);}
        int checked=-1;String label="Driver unavailable. Select another driver.";
        for(int i=0;i<labels.size();i++){
            RadioButton choice=new RadioButton(this);choice.setId(View.generateViewId());choice.setText(labels.get(i));choice.setTextColor(INK);choice.setTextSize(14);
            final String chosenMode=modes.get(i),chosenPath=paths.get(i),chosenLabel=labels.get(i);
            choice.setEnabled(!busy&&(!chosenMode.equals("custom")||customDriversSupported()));
            driverChoices.addView(choice);driverOptions.add(choice);
            if(mode.equals(chosenMode)&&(!mode.equals("custom")||path.equals(chosenPath))){checked=choice.getId();label=chosenLabel;}
            choice.setTag(new String[]{chosenMode,chosenPath,chosenLabel});
        }
        if(checked!=-1)driverChoices.check(checked);driverStatus.setText(label);
        driverChoices.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener(){public void onCheckedChanged(RadioGroup group,int id){
            RadioButton button=(RadioButton)group.findViewById(id);if(button==null)return;
            String[] value=(String[])button.getTag();selected.edit().putString("mode",value[0]).putString("path",value[1]).apply();driverStatus.setText(value[2]);
        }});
        addDriver.setEnabled(!busy&&customDriversSupported());
    }
    private void importDriver(final Uri uri){
        if(!customDriversSupported()){report("Driver not supported","GPU driver ZIP packages require Android ARM64 / Adreno.");return;}
        setBusy(true);status("Adding GPU driver...","Saving the ZIP and validating the driver library.");
        worker.execute(new Runnable(){public void run(){
            try{
                String name=null;
                try(Cursor cursor=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                    if(cursor!=null&&cursor.moveToFirst())name=cursor.getString(0);
                }
                final DriverLibrary.Driver added;
                try(InputStream input=getContentResolver().openInputStream(uri)){
                    if(input==null)throw new java.io.IOException("Cannot read the ZIP file.");
                    added=new DriverZipImporter(getFilesDir()).add(input,name);
                }
                if(!getSharedPreferences("gpu_driver",MODE_PRIVATE).edit().putString("mode","custom").putString("path",added.file.getAbsolutePath()).commit())
                    throw new java.io.IOException("Cannot save the selected driver.");
                runOnUiThread(new Runnable(){public void run(){if(!isFinishing()&&!isDestroyed()){setBusy(false);updateDrivers();status("GPU driver added",added.label+" selected for the next session.");}}});
            }catch(final Exception error){Log.e("TFLauncher","Driver import failed",error);report("Could not add GPU driver",error.getMessage());}
        }});
    }
    private int selectedResolution(){int scale=preferences.getInt("render_scale",50);for(int i=0;i<SCALES.length;++i)if(SCALES[i]==scale)return i;return 0;}
    private void updateResolution(){resolution.setText(RESOLUTIONS[selectedResolution()]+"  ›");}
    private void chooseResolution(){
        if(busy)return;
        new AlertDialog.Builder(this).setTitle("Internal resolution")
            .setSingleChoiceItems(RESOLUTIONS,selectedResolution(),new DialogInterface.OnClickListener(){@Override public void onClick(DialogInterface dialog,int index){
                preferences.edit().putInt("render_scale",SCALES[index]).apply();updateResolution();dialog.dismiss();
            }}).setNegativeButton("Cancel",null).show();
    }
    private int selectedAspect(){int value=preferences.getInt("aspect",0);return value>=0&&value<ASPECTS.length?value:0;}
    private void updateAspect(){aspect.setText(ASPECTS[selectedAspect()]+"  ›");}
    private void chooseAspect(){
        if(busy)return;
        new AlertDialog.Builder(this).setTitle("Aspect ratio")
            .setSingleChoiceItems(ASPECTS,selectedAspect(),new DialogInterface.OnClickListener(){@Override public void onClick(DialogInterface dialog,int index){
                preferences.edit().putInt("aspect",index).apply();updateAspect();dialog.dismiss();
            }}).setNegativeButton("Cancel",null).show();
    }
    /** Even base width for a 720-pixel-high mode; "Match screen" follows the real display shape. */
    private int baseWidth(){
        int choice=ASPECT_WIDTHS[selectedAspect()];if(choice!=0)return choice;
        android.util.DisplayMetrics metrics=new android.util.DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(metrics);
        float ratio=(float)Math.max(metrics.widthPixels,metrics.heightPixels)/Math.max(1,Math.min(metrics.widthPixels,metrics.heightPixels));
        int width=Math.round(GameSettings.BASE_HEIGHT*ratio/2f)*2;
        return Math.max(1280,Math.min(2560,width));
    }
    private void setBusy(boolean value){
        busy=value;choose.setEnabled(!value);chooseAssets.setEnabled(!value);
        play.setEnabled(!value&&ready&&BuildInfo.DXVK_AVAILABLE);play.setAlpha(play.isEnabled()?1f:.45f);
        for(View option:options){option.setEnabled(!value);option.setAlpha(value?.55f:1f);}
        if(addDriver!=null)addDriver.setEnabled(!value&&customDriversSupported());
        for(View option:driverOptions){String[] selected=(String[])option.getTag();option.setEnabled(!value&&(!selected[0].equals("custom")||customDriversSupported()));}
        progress.setVisibility(value?View.VISIBLE:View.GONE);
        cancelImport.setVisibility(importer!=null?View.VISIBLE:View.GONE);cancelImport.setEnabled(importer!=null);
    }
    private File gameDirectory(){return new File(getFilesDir(),"game");}
    private File gameImage(){return new File(gameDirectory(),"Transformers.exe");}
    private void status(String title,String detail){state.setText(title);message.setText(detail);}
    private void report(final String title,final String detail){runOnUiThread(new Runnable(){@Override public void run(){
        if(!isFinishing()&&!isDestroyed()){setBusy(false);status(title,detail);}
    }});}

    private void refresh(){
        if(importer!=null)return;
        setBusy(true);
        worker.execute(new Runnable(){@Override public void run(){
            try {
                File root=gameDirectory();
                final boolean image=GameSources.hasExe(MainActivity.this);
                final int present=GameSources.available(MainActivity.this),total=GameSources.manifest(MainActivity.this).getJSONArray("files").length();
                final GameSettings settings=GameSettings.load(root);
                runOnUiThread(new Runnable(){@Override public void run(){
                    if(isFinishing()||isDestroyed())return;
                    syncing=true;
                    highRes.setChecked(preferences.getBoolean("high_res_textures",settings.highResTextures));
                    bloom.setChecked(preferences.getBoolean("bloom",settings.bloom));
                    shadows.setChecked(preferences.getBoolean("shadows",settings.shadows));
                    motionBlur.setChecked(preferences.getBoolean("motion_blur",settings.motionBlur));
                    showFps.setChecked(preferences.getBoolean("show_fps",false));
                    syncing=false;ready=image&&present==total;
                    exeState.setText(image?"EXE  ·  Ready":"EXE  ·  Not selected");exeState.setTextColor(image?0xFF94D4B2:MUTED);
                    dataState.setText("DATA  ·  "+present+" / "+total+" files in the source folder");dataState.setTextColor(present==total?0xFF94D4B2:MUTED);
                    setBusy(false);
                    status(ready?"Ready to play":"Select your game files",ready?"Game data is read directly from your folder. Adjust graphics, then play.":"Select your game folder and EXE. Files are read directly without copying.");
                }});
            } catch(Exception error){Log.e("TFLauncher","Cannot load game setup",error);report("Settings unavailable",error.getMessage());}
        }});
    }

    private void launchGame(){
        if(busy||!ready)return;
        final int index=selectedResolution();final boolean hires=highRes.isChecked(),useBloom=bloom.isChecked(),useShadows=shadows.isChecked(),blur=motionBlur.isChecked();
        final boolean fpsEnabled=showFps.isChecked();final int wide=baseWidth();
        setBusy(true);status("Starting game...","Applying graphics settings.");
        worker.execute(new Runnable(){@Override public void run(){
            try {
                final int renderScale=GameSettings.prepareLaunch(gameDirectory(),hires,SCALES[index],useBloom,useShadows,blur,wide);
                Log.i("TFLauncher","Launch base="+wide+"x"+GameSettings.BASE_HEIGHT+" scale="+SCALES[index]+" highRes="+hires+" bloom="+useBloom+" shadows="+useShadows+" motionBlur="+blur+" showFps="+fpsEnabled);
                runOnUiThread(new Runnable(){@Override public void run(){
                    if(isFinishing()||isDestroyed())return;
                    setBusy(false);Intent intent=new Intent(MainActivity.this,GameActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    // Each launch restores an accepted PC mode before the bridge scales the backbuffer once.
                    intent.putExtra("render_scale",renderScale);intent.putExtra("show_fps",fpsEnabled);startActivity(intent);
                }});
            } catch(Exception error){Log.e("TFLauncher","Cannot apply graphics settings",error);report("Could not start game",error.getMessage());}
        }});
    }

    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        if(request==PICK_DRIVER){importDriver(data.getData());return;}
        if(request==PICK_SAVE){importSave(data.getData());return;}
        if(request==EXPORT_SAVE){exportSaveTo(data.getData());return;}
        if(request==EXPORT_LOG){exportLogTo(data.getData());return;}
        try{getContentResolver().takePersistableUriPermission(data.getData(),Intent.FLAG_GRANT_READ_URI_PERMISSION);}
        catch(SecurityException error){report("Folder permission unavailable","Select a local file location and allow persistent access.");return;}
        if(request==PICK_ASSETS){importAssets(data.getData());return;}
        if(request!=PICK_IMAGE)return;
        final Uri uri=data.getData();setBusy(true);status("Preparing EXE...","Verifying the selected game executable.");
        worker.execute(new Runnable(){@Override public void run(){try{
            GameSources.selectExe(MainActivity.this,uri);
            runOnUiThread(new Runnable(){@Override public void run(){if(!isFinishing()&&!isDestroyed())refresh();}});
        }catch(Exception error){Log.e("TFLauncher","EXE selection failed",error);report("EXE not accepted","Select Transformers.exe from the supported game version.");}}});
    }
    private void updateSaves(){
        if(saveStatus==null)return;
        File save=SaveData.newest(gameDirectory());
        saveStatus.setText(save==null?"No save yet. Import one or save in the game.":"Save: "+save.getName()+"  ·  "+Math.max(1,save.length()/1024)+" KB");
    }
    private String displayName(Uri uri){
        Cursor cursor=null;
        try{cursor=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null);
            if(cursor!=null&&cursor.moveToFirst())return cursor.getString(0);}
        catch(Exception ignored){}
        finally{if(cursor!=null)cursor.close();}
        return null;
    }
    private void importSave(final Uri uri){
        final String name=displayName(uri);
        worker.execute(new Runnable(){@Override public void run(){
            try{
                InputStream input=getContentResolver().openInputStream(uri);
                if(input==null)throw new java.io.IOException("Cannot open the selected file.");
                String saved;
                try{saved=SaveData.importSave(gameDirectory(),name,input);}finally{input.close();}
                runOnUiThread(new Runnable(){@Override public void run(){updateSaves();}});
                report("Save imported",saved+" is ready.\n\nSave folder:\n"+SaveData.listing(gameDirectory())+"\n\nStart the game and use Load Game.");
            }catch(Exception error){Log.e("TFLauncher","Save import failed",error);report("Save not imported",error.getMessage());}
        }});
    }
    private void exportSave(){
        File save=SaveData.newest(gameDirectory());
        if(save==null){report("No save found","The game has not created a save yet. Save in the game first, or import one.");return;}
        Intent create=new Intent(Intent.ACTION_CREATE_DOCUMENT);create.setType("application/octet-stream");
        create.addCategory(Intent.CATEGORY_OPENABLE);create.putExtra(Intent.EXTRA_TITLE,save.getName());
        startActivityForResult(create,EXPORT_SAVE);
    }
    private void exportSaveTo(final Uri uri){
        worker.execute(new Runnable(){@Override public void run(){
            try{
                File save=SaveData.newest(gameDirectory());
                if(save==null)throw new java.io.IOException("No save to export.");
                java.io.OutputStream output=getContentResolver().openOutputStream(uri,"wt");
                if(output==null)throw new java.io.IOException("Cannot write to the selected location.");
                try{SaveData.copyTo(save,output);}finally{output.close();}
                report("Save exported",save.getName()+" was copied to the location you chose.");
            }catch(Exception error){Log.e("TFLauncher","Save export failed",error);report("Save not exported",error.getMessage());}
        }});
    }
    private void exportLog(){
        File log=new File(getFilesDir(),"dxvk-runtime.log");
        if(!log.isFile()||log.length()==0){report("No log yet","Play the game until the problem happens, then export the log.");return;}
        Intent create=new Intent(Intent.ACTION_CREATE_DOCUMENT);create.setType("text/plain");
        create.addCategory(Intent.CATEGORY_OPENABLE);create.putExtra(Intent.EXTRA_TITLE,"tftm-runtime.log");
        startActivityForResult(create,EXPORT_LOG);
    }
    private void exportLogTo(final Uri uri){
        worker.execute(new Runnable(){@Override public void run(){
            try{
                File log=new File(getFilesDir(),"dxvk-runtime.log");
                java.io.OutputStream output=getContentResolver().openOutputStream(uri,"wt");
                if(output==null)throw new java.io.IOException("Cannot write to the selected location.");
                try{SaveData.copyTo(log,output);}finally{output.close();}
                report("Log exported","The game log ("+Math.max(1,log.length()/1024)+" KB) was copied to the location you chose.");
            }catch(Exception error){Log.e("TFLauncher","Log export failed",error);report("Log not exported",error.getMessage());}
        }});
    }
    private void importAssets(Uri tree){
        final AssetImporter task=new AssetImporter(getApplicationContext(),tree,gameDirectory(),new AssetImporter.Listener(){
            @Override public void update(final String text){runOnUiThread(new Runnable(){@Override public void run(){
                if(!isFinishing()&&!isDestroyed())status("Preparing game data...",text);
            }});}
        });
        importer=task;setBusy(true);status("Verifying game folder...","Files are read directly from this folder without copying.");
        worker.execute(new Runnable(){@Override public void run(){
            try{task.run();importer=null;runOnUiThread(new Runnable(){@Override public void run(){if(!isFinishing()&&!isDestroyed())refresh();}});}
            catch(Exception error){importer=null;Log.e("TFLauncher","Source verification interrupted",error);report("Verification incomplete",error.getMessage()+"\nSelect your game folder again to verify the source files.");}
        }});
    }
    @Override protected void onDestroy(){
        final AssetImporter task=importer;if(task!=null)cancellationWorker.execute(new Runnable(){@Override public void run(){task.cancel();}});
        worker.shutdownNow();cancellationWorker.shutdown();super.onDestroy();
    }
}
