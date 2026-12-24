package io.github.ggomgi.hannun;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.*;
import android.net.Uri;
import android.provider.Settings;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class Updates {
    private static final String REPO="GGomgi/hwp-viewer-android";
    private final MainActivity activity;
    private File pending;
    Updates(MainActivity activity){ this.activity=activity; }

    private static void fetch(String url, OutputStream out, long limit) throws Exception {
        for(int i=0;i<5;i++) {
            URL target=new URL(url);
            String host=target.getHost();
            if (!"https".equals(target.getProtocol()) ||
                !(host.equals("github.com") || host.equals("api.github.com") || host.endsWith(".githubusercontent.com")))
                throw new IOException();
            HttpsURLConnection c=(HttpsURLConnection)target.openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent","Hannun-Android");
            try {
                int status=c.getResponseCode();
                if(status>=300 && status<400){
                    url=new URL(target,c.getHeaderField("Location")).toString();
                    continue;
                }
                if(status!=200) throw new IOException();
                try(InputStream in=c.getInputStream()){MainActivity.copy(in,out,limit);}
                return;
            } finally {c.disconnect();}
        }
        throw new IOException();
    }
    void check() {
        activity.busy("업데이트 확인 중…");
        activity.worker.execute(()-> {
            try {
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                fetch("https://api.github.com/repos/"+REPO+"/releases/latest",out,1024*1024);
                JSONObject latest=new JSONObject(out.toString("UTF-8"));
                String tag=latest.getString("tag_name");
                if(!tag.matches("v[0-9]{1,3}\\.[0-9]{1,2}\\.[0-9]{1,2}")) throw new IOException();
                String version=tag.substring(1);
                String[] fields=version.split("\\.");
                long code=Long.parseLong(fields[0])*10000+Long.parseLong(fields[1])*100+Long.parseLong(fields[2]);
                if(code<=activity.info().getLongVersionCode()){
                    activity.finishTask("현재 최신 버전입니다.");
                    return;
                }
                String name="hannun-"+version+".apk";
                JSONArray assets=latest.getJSONArray("assets");
                for(int i=0;i<assets.length();i++){
                    JSONObject asset=assets.getJSONObject(i);
                    if(!name.equals(asset.getString("name"))) continue;
                    String digest=asset.getString("digest");
                    if(!digest.matches("sha256:[0-9a-f]{64}")) throw new IOException();
                    activity.runOnUiThread(()-> {
                        activity.busy(null);
                        if(activity.isDestroyed() || activity.isFinishing()) return;
                        new AlertDialog.Builder(activity).setTitle("새 버전 "+version)
                            .setMessage("업데이트 파일을 내려받고 설치 화면을 열까요?")
                            .setNegativeButton("취소",null)
                            .setPositiveButton("업데이트",(d,w)->download(tag,name,digest,code)).show();
                    });
                    return;
                }
                throw new IOException();
            } catch(Exception e){ activity.finishTask("업데이트를 확인할 수 없습니다. 잠시 후 다시 시도해 주세요."); }
        });
    }
    private void download(String tag,String name,String digest,long code) {
        activity.busy("업데이트 다운로드 중…");
        activity.worker.execute(()-> {
            File apk=new File(activity.getCacheDir(),UUID.randomUUID()+".apk");
            try {
                MessageDigest hash=MessageDigest.getInstance("SHA-256");
                try(OutputStream out=new java.security.DigestOutputStream(new FileOutputStream(apk),hash)){
                    fetch("https://github.com/"+REPO+"/releases/download/"+tag+"/"+name,out,100L*1024*1024);
                }
                StringBuilder actual=new StringBuilder("sha256:");
                for(byte b:hash.digest()) actual.append(String.format(Locale.ROOT,"%02x",b&255));
                PackageInfo candidate=activity.getPackageManager().getPackageArchiveInfo(apk.getPath(),PackageManager.GET_SIGNING_CERTIFICATES);
                PackageInfo installed=activity.info();
                if(!digest.equals(actual.toString()) || candidate==null ||
                    !installed.packageName.equals(candidate.packageName) || candidate.getLongVersionCode()!=code ||
                    code<=installed.getLongVersionCode() || !tag.equals("v"+candidate.versionName) ||
                    !Arrays.equals(installed.signingInfo.getApkContentsSigners(),candidate.signingInfo.getApkContentsSigners()))
                    throw new IOException();
                activity.runOnUiThread(()-> {
                    activity.busy(null);
                    if(activity.isDestroyed() || activity.isFinishing()) return;
                    pending=apk;
                    if(activity.getPackageManager().canRequestPackageInstalls()) install();
                    else activity.launch(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:"+activity.getPackageName())),MainActivity.PERMISSION);
                });
            } catch(Exception e){
                apk.delete();
                activity.finishTask("다운로드 또는 업데이트 파일 검증에 실패했습니다.");
            }
        });
    }
    void install() {
        if (pending==null || !activity.getPackageManager().canRequestPackageInstalls()){
            activity.message("설치 권한을 허용한 후 업데이트를 다시 확인해 주세요.");
            return;
        }
        Uri uri=ShareProvider.uri(pending,"hannun.apk");
        activity.launch(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),-1);
        pending=null;
    }
}
