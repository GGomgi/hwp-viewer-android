package io.github.ggomgi.hannun;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.util.Base64;
import java.io.*;
import java.util.Locale;
import java.util.ArrayList;

final class Export {
    private final MainActivity activity;
    private final String format, mime, base;
    private Uri target;
    private boolean allImages;
    private final ArrayList<Uri> saved=new ArrayList<>();
    private PdfDocument pdf;
    int index;
    Export(MainActivity activity,String format){
        this.activity=activity;
        this.format=format;
        mime=format.equals("pdf")?"application/pdf":format.equals("jpg")?"image/jpeg":"image/png";
        base=activity.name.substring(0,activity.name.lastIndexOf('.'));
    }
    void choose(){
        if(!format.equals("pdf") && activity.count>1){
            new AlertDialog.Builder(activity).setTitle("이미지로 저장")
                .setItems(new String[]{"현재 쪽 ("+(activity.current+1)+"쪽)","모든 쪽을 폴더에 저장"},
                    (d,i)->pick(i==1)).show();
        }else pick(false);
    }
    private String filename(){
        String suffix=activity.count>1 && !format.equals("pdf")?String.format(Locale.ROOT,"-%03d",index+1):"";
        return base+suffix+"."+format;
    }
    private void pick(boolean all){
        allImages=all;
        activity.job=this;
        index=all||format.equals("pdf")?0:activity.current;
        if(all)activity.launch(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),MainActivity.SAVE_ALL);
        else activity.launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(mime).putExtra(Intent.EXTRA_TITLE,filename()),MainActivity.SAVE);
    }
    void start(Uri target){
        this.target=target;
        if(format.equals("pdf"))pdf=new PdfDocument();
        request();
    }
    private void request(){
        if(activity.isDestroyed()||activity.web==null){if(pdf!=null)pdf.close();return;}
        activity.busy("저장 중  "+(index+1)+" / "+activity.count);
        activity.web.evaluateJavascript("exportPage("+index+",'"+format+"')",null);
    }
    void receive(String encoded,int width,int height){
        activity.worker.execute(()->{
            try{
                if(encoded.isEmpty())throw new IOException();
                byte[] bytes=Base64.decode(encoded,Base64.DEFAULT);
                if(pdf!=null){
                    Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
                    try{
                        // The renderer reports CSS pixels (96 dpi). Use PDF points (72 dpi).
                        int w=Math.round(width*0.75f), h=Math.round(height*0.75f);
                        PdfDocument.Page page=pdf.startPage(new PdfDocument.PageInfo.Builder(w,h,index+1).create());
                        try{page.getCanvas().drawBitmap(bitmap,null,new Rect(0,0,w,h),null);}
                        finally{pdf.finishPage(page);}
                    }finally{if(bitmap!=null)bitmap.recycle();}
                    if(index==activity.count-1){
                        try(OutputStream out=activity.getContentResolver().openOutputStream(target,"wt")){pdf.writeTo(out);}
                        pdf.close();
                        saved.add(target);
                    }
                }else{
                    Uri dest=target;
                    if(allImages){
                        Uri parent=DocumentsContract.buildDocumentUriUsingTree(target,DocumentsContract.getTreeDocumentId(target));
                        dest=DocumentsContract.createDocument(activity.getContentResolver(),parent,mime,filename());
                    }
                    try(OutputStream out=activity.getContentResolver().openOutputStream(dest,"wt")){out.write(bytes);}
                    saved.add(dest);
                }
                if((pdf!=null||allImages) && ++index<activity.count)activity.runOnUiThread(this::request);
                else activity.runOnUiThread(this::complete);
            }catch(Exception e){
                if(pdf!=null)pdf.close();
                activity.finishTask("저장하지 못했습니다. 저장 공간과 위치를 확인해 주세요.");
            }
        });
    }
    private void complete(){
        if(activity.isDestroyed()||activity.isFinishing())return;
        activity.job=null;
        activity.busy(null);
        boolean multiple=saved.size()>1;
        String result=multiple?format.toUpperCase(Locale.ROOT)+" 이미지 "+saved.size()+"장을 저장했습니다."
            :format.toUpperCase(Locale.ROOT)+" 파일을 저장했습니다.";
        new AlertDialog.Builder(activity).setTitle("저장 완료").setMessage(result)
            .setNeutralButton("닫기",null)
            .setNegativeButton("공유하기",(d,w)->share())
            .setPositiveButton("파일 열기",(d,w)->open()).show();
    }
    private void open(){
        if(saved.size()==1){view(saved.get(0));return;}
        String[] labels=new String[saved.size()];
        for(int i=0;i<labels.length;i++)labels[i]=(i+1)+"쪽";
        new AlertDialog.Builder(activity).setTitle("열 이미지 선택")
            .setItems(labels,(d,i)->view(saved.get(i))).show();
    }
    private void view(Uri uri){
        activity.launch(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),-1);
    }
    private void share(){
        // Bound the size of both the Binder transaction and the permission grant list.
        final int batch=50;
        if(saved.size()<=batch){send(saved);return;}
        String[] ranges=new String[(saved.size()+batch-1)/batch];
        for(int i=0;i<ranges.length;i++)
            ranges[i]=(i*batch+1)+"~"+Math.min((i+1)*batch,saved.size())+"쪽";
        new AlertDialog.Builder(activity).setTitle("공유할 범위 선택")
            .setItems(ranges,(d,i)->send(new ArrayList<>(saved.subList(i*batch,Math.min((i+1)*batch,saved.size()))))).show();
    }
    private void send(ArrayList<Uri> files){
        boolean single=files.size()==1;
        Intent intent=new Intent(single?Intent.ACTION_SEND:Intent.ACTION_SEND_MULTIPLE)
            .setType(mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if(single)intent.putExtra(Intent.EXTRA_STREAM,files.get(0));
        else intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM,files);
        ClipData clip=ClipData.newRawUri("변환 파일",files.get(0));
        for(int i=1;i<files.size();i++)clip.addItem(new ClipData.Item(files.get(i)));
        intent.setClipData(clip);
        activity.launch(Intent.createChooser(intent,"변환 파일 공유"),-1);
    }
}
