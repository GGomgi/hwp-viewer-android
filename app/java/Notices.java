package io.github.ggomgi.hannun;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageInfo;
import java.io.*;
import org.json.*;

final class Notices {
    private final MainActivity activity;

    Notices(MainActivity activity){this.activity=activity;}

    void afterUpdate(){
        try{
            PackageInfo pkg=activity.info();
            SharedPreferences prefs=activity.getSharedPreferences("notices",Context.MODE_PRIVATE);
            long previous=prefs.getLong("seen",0);
            long version=pkg.getLongVersionCode();
            if(previous>=version)return;
            // Earlier releases had no "seen" preference. Distinguish them from a fresh install.
            boolean upgraded=previous>0 || pkg.lastUpdateTime>pkg.firstInstallTime;
            if(upgraded) show(true);
            prefs.edit().putLong("seen",version).apply();
        }catch(Exception ignored){
            // A missing notice must never prevent opening a document.
        }
    }

    void history(){
        try { show(false); }
        catch(Exception e){activity.message("공지사항을 읽을 수 없습니다.");}
    }

    private void show(boolean latestOnly) throws Exception {
        JSONArray releases;
        try(InputStream file=activity.getAssets().open("releases.json")){
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            MainActivity.copy(file,bytes,1024*1024);
            releases=new JSONArray(bytes.toString("UTF-8"));
        }
        String title=latestOnly?"한눈 HWP "+releases.getJSONObject(0).getString("version")+" 업데이트":"공지사항";
        StringBuilder message=new StringBuilder();
        for(int i=0;i<(latestOnly?1:releases.length());i++){
            JSONObject entry=releases.getJSONObject(i);
            if(i>0)message.append("\n\n");
            if(!latestOnly)message.append("v").append(entry.getString("version")).append("\n");
            JSONArray lines=entry.getJSONArray("body");
            for(int j=0;j<lines.length();j++){
                if(j>0)message.append("\n\n");
                message.append("• ").append(lines.getString(j));
            }
        }
        new AlertDialog.Builder(activity).setTitle(title).setMessage(message)
            .setPositiveButton(latestOnly?"확인":"닫기",null).show();
    }
}
