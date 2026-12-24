package io.github.ggomgi.hannun;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.text.TextUtils;
import android.widget.TextView;
import android.view.*;
import android.widget.ArrayAdapter;
import java.util.*;
import org.json.*;

// Only the file names cross the WebView bridge. The original document URIs stay here.
final class RecentDocuments {
    private static final int LIMIT=10;
    private static final int READ=Intent.FLAG_GRANT_READ_URI_PERMISSION;
    private final MainActivity activity;
    private final SharedPreferences prefs;
    private final ArrayList<Uri> uris=new ArrayList<>();
    private final ArrayList<String> names=new ArrayList<>();

    RecentDocuments(MainActivity activity) {
        this.activity=activity;
        prefs=activity.getSharedPreferences("recent",Context.MODE_PRIVATE);
        try {
            JSONArray items=new JSONArray(prefs.getString("items","[]"));
            for(int i=0;i<items.length() && uris.size()<LIMIT;i++){
                JSONObject item=items.getJSONObject(i);
                Uri uri=Uri.parse(item.getString("uri"));
                String name=item.getString("name");
                if("content".equals(uri.getScheme()) && !uris.contains(uri) && MainActivity.supported(name)){
                    uris.add(uri);
                    names.add(name);
                }
            }
        }catch(JSONException ignored){}
    }
    private void save(){
        JSONArray items=new JSONArray();
        for(int i=0;i<uris.size();i++){
            Map<String,String> item=new HashMap<>();
            item.put("uri",uris.get(i).toString());
            item.put("name",names.get(i));
            items.put(new JSONObject(item));
        }
        prefs.edit().putString("items",items.toString()).apply();
        renderHome();
    }
    void renderHome(){
        if(activity.document==null && activity.web!=null)
            activity.web.evaluateJavascript("showRecent("+new JSONArray(names)+")",null);
    }
    void record(Uri uri,String name){
        try {
            // Some senders only offer a temporary grant. Do not request wider storage access.
            activity.getContentResolver().takePersistableUriPermission(uri,READ);
        }catch(SecurityException | IllegalArgumentException ignored){}
        int old=uris.indexOf(uri);
        if(old>=0){ uris.remove(old); names.remove(old); }
        uris.add(0,uri);
        names.add(0,name);
        if(uris.size()>LIMIT) remove(LIMIT);
        save();
    }
    private void remove(int index){
        Uri uri=uris.remove(index);
        names.remove(index);
        try {activity.getContentResolver().releasePersistableUriPermission(uri,READ);}
        catch(SecurityException | IllegalArgumentException ignored){}
    }
    void select(int index){
        if(index>=0 && index<uris.size()) activity.read(uris.get(index),true);
    }
    void clear(){
        if(uris.isEmpty())return;
        new AlertDialog.Builder(activity).setTitle("최근 문서 기록 지우기")
            .setMessage("목록에서만 지우며 원본 파일은 그대로 남습니다.")
            .setNegativeButton("취소",null).setPositiveButton("기록 지우기",(d,w)->{
                while(!uris.isEmpty())remove(uris.size()-1);
                save();
            }).show();
    }
    void unavailable(Uri uri){
        new AlertDialog.Builder(activity).setTitle("문서를 다시 선택해 주세요")
            .setMessage("파일 위치가 바뀌었거나 읽기 권한이 만료되었을 수 있습니다.")
            .setNegativeButton("닫기",null).setPositiveButton("파일 찾기",(d,w)->activity.choose(false))
            .setNeutralButton("목록에서 삭제",(d,w)->{
                int i=uris.indexOf(uri);
                if(i>=0){remove(i);save();}
            }).show();
    }
    void picker(){
        if(uris.isEmpty()){activity.choose(false);return;}
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(activity,android.R.layout.simple_list_item_1,names){
            @Override public View getView(int position,View convert,ViewGroup parent){
                TextView row=(TextView)super.getView(position,convert,parent);
                row.setTextSize(15);
                row.setSingleLine();
                row.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                return row;
            }
        };
        new AlertDialog.Builder(activity).setTitle("최근 문서")
            .setAdapter(adapter,(d,i)->select(i))
            .setNeutralButton("기록 지우기",(d,w)->clear())
            .setNegativeButton("닫기",null)
            .setPositiveButton("파일 찾기",(d,w)->activity.choose(false)).show();
    }
}
