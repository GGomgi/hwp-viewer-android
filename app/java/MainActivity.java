package io.github.ggomgi.hannun;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import android.text.TextUtils;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    static final int OPEN=10, FOLDER=11, SAVE=12, SAVE_ALL=13, PERMISSION=14;
    static final String ORIGIN="https://reader.invalid";
    static final String[] TYPES={"application/x-hwp","application/hwp","application/vnd.hancom.hwp",
        "application/vnd.hancom.hwpx","application/vnd.hancom.hwp+xml","application/haansofthwp",
        "application/haansofthwpx","application/x-hwpx","application/hwpx"};
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final Updates updates=new Updates(this);
    final Notices notices=new Notices(this);
    RecentDocuments recent;
    WebView web;
    TextView title,counter,progress,share,more,open;
    String name,nextName;
    volatile File incoming;
    File document;
    int count,current;
    boolean ready,working;
    Uri pendingUri, incomingUri;
    Export job;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    PackageInfo info() throws Exception {
        return getPackageManager().getPackageInfo(getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
    }
    void message(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void busy(String s){
        working=s!=null;
        progress.setText(s);
        progress.setVisibility(working?View.VISIBLE:View.GONE);
        share.setEnabled(!working && document!=null);
        share.setAlpha(share.isEnabled()?1f:0.4f);
        open.setEnabled(!working);
        more.setEnabled(!working);
    }
    void finishTask(String s){
        runOnUiThread(()->{
            if(isDestroyed()) return;
            job=null;
            busy(null);
            message(s);
        });
    }
    TextView label(String text,int size,int color){
        TextView v=new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER);
        return v;
    }
    TextView action(LinearLayout row,String text,String desc,int width,View.OnClickListener listener){
        TextView v=label(text,width==48?24:15,0xff1b3966);
        v.setContentDescription(desc);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setOnClickListener(listener);
        android.util.TypedValue value=new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground,value,true);
        v.setBackgroundResource(value.resourceId);
        row.addView(v,dp(width),dp(54));
        return v;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        recent=new RecentDocuments(this);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        if(Build.VERSION.SDK_INT>=30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,insets)->{
                Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(i.left,i.top,i.right,i.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(17),0,dp(3),0);
        title=label("한눈 HWP",17,0xff162949);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setSingleLine();
        title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        row.addView(title,new LinearLayout.LayoutParams(0,-1,1));
        open=action(row,"열기","파일 열기",56,v->recent.picker());
        open.setOnLongClickListener(v->{choose(true);return true;});
        share=action(row,"공유","원본 공유",56,v->share());
        more=action(row,"⋯","더보기",48,v->menu());
        root.addView(row,-1,dp(56));
        View line=new View(this);line.setBackgroundColor(0xffe9edf4);
        root.addView(line,-1,dp(1));
        FrameLayout frame=new FrameLayout(this);
        root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        web=new WebView(this);
        web.setBackgroundColor(0xfff2f5fa);
        frame.addView(web,-1,-1);
        counter=label("",13,Color.WHITE);
        GradientDrawable pill=new GradientDrawable();
        pill.setColor(0xda22334b);
        pill.setCornerRadius(dp(18));
        counter.setBackground(pill);
        counter.setPadding(dp(14),dp(7),dp(14),dp(7));
        counter.setVisibility(View.GONE);
        FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM);
        pos.bottomMargin=dp(16);
        frame.addView(counter,pos);
        progress=label("",16,0xff235bd7);
        progress.setBackgroundColor(0xefffffff);
        progress.setClickable(true);
        frame.addView(progress,-1,-1);
        setContentView(root);
        busy("뷰어 준비 중…");
        pendingUri=Intent.ACTION_VIEW.equals(getIntent().getAction())?getIntent().getData():null;
        File[] files=getCacheDir().listFiles();
        if(files!=null) for(File f:files) if(f.isFile() && f.lastModified()<System.currentTimeMillis()-86400000L) f.delete();
        configure();
        notices.afterUpdate();
    }
    private void configure(){
        WebSettings s=web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);
        web.addJavascriptInterface(new Bridge(),"Reader");
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
                String url=r.getUrl().toString();
                try{
                    if(url.startsWith(ORIGIN+"/")){
                        String path=url.substring(ORIGIN.length()+1);
                        File f=incoming;
                        if(f!=null && path.equals("file/"+f.getName()))
                            return new WebResourceResponse("application/octet-stream",null,new FileInputStream(f));
                        if(path.matches("index\\.html|viewer\\.js|rhwp\\.js|rhwp_bg\\.wasm")){
                            String mime=path.endsWith(".js")?"text/javascript":path.endsWith(".wasm")?"application/wasm":"text/html";
                            return new WebResourceResponse(mime,path.endsWith(".wasm")?null:"UTF-8",getAssets().open(path));
                        }
                    }
                }catch(IOException ignored){}
                return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",null,null);
            }
            @Override public boolean onRenderProcessGone(WebView w,RenderProcessGoneDetail detail){
                ((ViewGroup)w.getParent()).removeView(w);
                w.destroy();
                web=null;
                message("표시할 수 없는 문서입니다.");
                setIntent(new Intent());
                recreate();
                return true;
            }
        });
        web.loadUrl(ORIGIN+"/index.html");
    }
    final class Bridge {
        @JavascriptInterface public void ready(boolean ok){ runOnUiThread(()->{
            if(isFinishing()||isDestroyed())return;
            if(!ok){busy("Android System WebView를 업데이트해 주세요."); more.setEnabled(true);return;}
            ready=true;
            busy(null);
            recent.renderHome();
            if(pendingUri!=null) read(pendingUri,false);
            pendingUri=null;
        });}
        @JavascriptInterface public void open(boolean tree){runOnUiThread(()->{if(ready&&!working)choose(tree);});}
        @JavascriptInterface public void reopen(int index){runOnUiThread(()->{
            if(ready&&!working&&document==null) recent.select(index);
        });}
        @JavascriptInterface public void clearRecent(){runOnUiThread(()->{
            if(ready&&!working&&document==null) recent.clear();
        });}
        @JavascriptInterface public void loaded(String id,int pages){runOnUiThread(()->{
            if(isDestroyed() || incoming==null || !incoming.getName().equals(id)) return;
            if(pages>0){
                document=incoming;
                name=nextName;
                recent.record(incomingUri,name);
                title.setText(name);
                count=pages;
                current=0;
                counter.setVisibility(View.VISIBLE);
                counter.setText("1 / "+count);
            }else{
                incoming.delete();
                message("문서를 열 수 없습니다. 손상, 암호 또는 지원 형식을 확인해 주세요.");
            }
            incoming=null;
            incomingUri=null;
            busy(null);
        });}
        @JavascriptInterface public void page(int index){runOnUiThread(()->{
            if(index>=0 && index<count){current=index;counter.setText((index+1)+" / "+count);}
        });}
        @JavascriptInterface public void encoded(int index,String data,int width,int height){
            runOnUiThread(()->{if(job!=null && job.index==index) job.receive(data,width,height);});
        }
    }
    void launch(Intent intent,int request){
        try { startActivityForResult(intent,request); }
        catch(Exception e){message("이 작업을 처리할 앱이 없습니다.");}
    }
    void choose(boolean tree){
        if(tree) new AlertDialog.Builder(this).setTitle("다른 방법으로 열기")
            .setItems(new String[]{"폴더에서 HWP·HWPX만 찾기","형식 미지정 파일에서 찾기"},(d,i)->{
                if(i==0)launch(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),FOLDER);
                else launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,
                        new String[]{"application/octet-stream","application/zip","application/x-zip-compressed"}),OPEN);
            }).show();
        else launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,TYPES),OPEN);
    }
    static boolean supported(String file){
        String s=file.toLowerCase(Locale.ROOT);
        return s.endsWith(".hwp")||s.endsWith(".hwpx");
    }
    private void listFolder(Uri tree){
        busy("문서 찾는 중…");
        worker.execute(()->{
            try{
                Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
                TreeMap<String,Uri> docs=new TreeMap<>();
                try(Cursor c=getContentResolver().query(children,new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    OpenableColumns.DISPLAY_NAME},null,null,null)){
                    while(c.moveToNext()){
                        String n=c.getString(1);
                        if(n!=null && supported(n)) docs.put(n,DocumentsContract.buildDocumentUriUsingTree(tree,c.getString(0)));
                    }
                }
                runOnUiThread(()->{
                    busy(null);
                    if(isDestroyed()||isFinishing()) return;
                    if(docs.isEmpty()){message("이 폴더에는 HWP·HWPX 문서가 없습니다.");return;}
                    String[] names=docs.keySet().toArray(new String[0]);
                    new AlertDialog.Builder(this).setTitle("파일 열기").setItems(names,(d,i)->read(docs.get(names[i]),false)).show();
                });
            }catch(Exception e){finishTask("폴더를 열 수 없습니다.");}
        });
    }
    static void copy(InputStream in,OutputStream out,long limit) throws IOException {
        byte[] buf=new byte[65536];
        int n;
        while((n=in.read(buf))!=-1){
            if((limit-=n)<0)throw new IOException("too large");
            out.write(buf,0,n);
        }
    }
    void read(Uri uri,boolean fromRecent){
        if(!"content".equals(uri.getScheme()) || ShareProvider.AUTH.equals(uri.getAuthority())){
            message("파일 열기에서 문서를 선택해 주세요.");return;
        }
        busy("문서 여는 중…");
        worker.execute(()->{
            File file=null;
            boolean sourceOpened=false;
            try{
                String display=null;
                try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                    if(c!=null&&c.moveToFirst())display=c.getString(0);
                }
                if(display==null)throw new FileNotFoundException();
                if(!supported(display)){
                    finishTask("HWP 또는 HWPX 파일만 열 수 있습니다.");return;
                }
                String ext=display.toLowerCase(Locale.ROOT).endsWith(".hwpx")?".hwpx":".hwp";
                file=new File(getCacheDir(),UUID.randomUUID()+ext);
                try(InputStream in=getContentResolver().openInputStream(uri); OutputStream out=new FileOutputStream(file)){
                    if(in==null)throw new FileNotFoundException();
                    sourceOpened=true;
                    copy(in,out,64L*1024*1024);
                }
                try(DataInputStream input=new DataInputStream(new FileInputStream(file))){
                    if(ext.equals(".hwp")?input.readLong()!=0xd0cf11e0a1b11ae1L:input.readInt()!=0x504b0304)
                        throw new IOException("format");
                }
                nextName=display.replace('/','_').replace('\\','_');
                incoming=file;
                runOnUiThread(()->{
                    if(web==null||isDestroyed())return;
                    incomingUri=uri;
                    if(web.canZoomOut()) web.zoomBy(0.15f);
                    web.evaluateJavascript("loadFile('"+incoming.getName()+"')",null);
                });
            }catch(Exception e){
                if(file!=null)file.delete();
                if(fromRecent&&!sourceOpened){
                    runOnUiThread(()->{
                        if(isDestroyed()||isFinishing())return;
                        busy(null);
                        recent.unavailable(uri);
                    });
                    return;
                }
                finishTask("파일을 읽지 못했습니다. HWP 5 또는 HWPX 형식과 64MB 제한을 확인해 주세요.");
            }
        });
    }
    private void share(){
        Uri uri=ShareProvider.uri(document,name);
        Intent send=new Intent(Intent.ACTION_SEND).setType(getContentResolver().getType(uri))
            .putExtra(Intent.EXTRA_STREAM,uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(name,uri));
        launch(Intent.createChooser(send,"원본 공유"),-1);
    }
    private void menu(){
        PopupMenu menu=new PopupMenu(this,more);
        String[] items={"PDF로 저장","JPG로 저장","PNG로 저장","업데이트 확인","공지사항","정보"};
        for(int i=0;i<items.length;i++)menu.getMenu().add(0,i,i,items[i]).setEnabled(i>=3||document!=null);
        menu.setOnMenuItemClickListener(item->{
            int id=item.getItemId();
            if(id==3)updates.check();
            else if(id==4)notices.history();
            else if(id==5)about();
            else new Export(this,new String[]{"pdf","jpg","png"}[id]).choose();
            return true;
        });
        menu.show();
    }
    private void about(){
        try {
            new AlertDialog.Builder(this).setTitle("한눈 HWP  "+info().versionName)
                .setMessage("광고 없이 기기 안에서 문서를 읽고 변환합니다.\n\n파일이 보이지 않으면 열기를 길게 누르세요.\n\n렌더링  rhwp 0.9.3 · MIT\n© 2025–2026 Edward Kim\n\n한글과컴퓨터의 한글 문서 파일(.hwp) 공개 문서를 참고한 독립 앱입니다.")
                .setNegativeButton("닫기",null).setPositiveButton("오픈소스 고지",(d,w)->licenses()).show();
        }catch(Exception ignored){}
    }
    private void licenses(){
        try{
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            for(String file:new String[]{"LICENSE","notices/THIRD_PARTY_LICENSES.md"})
                try(InputStream in=getAssets().open(file)){copy(in,out,2000000);}
            new AlertDialog.Builder(this).setTitle("오픈소스 고지").setMessage(out.toString("UTF-8")).setPositiveButton("닫기",null).show();
        }catch(Exception e){message("고지를 열 수 없습니다.");}
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==PERMISSION){updates.install();return;}
        if(result!=RESULT_OK || data==null || data.getData()==null){job=null;return;}
        Uri uri=data.getData();
        if(code==OPEN) read(uri,false);
        else if(code==FOLDER) listFolder(uri);
        else if((code==SAVE||code==SAVE_ALL)&&job!=null) job.start(uri);
    }
    @Override protected void onDestroy(){
        worker.shutdown();
        if(web!=null){web.removeJavascriptInterface("Reader");web.destroy();}
        super.onDestroy();
    }
}
