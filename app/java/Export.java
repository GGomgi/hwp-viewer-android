package io.github.ggomgi.hannun;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.util.Base64;
import java.io.*;
import java.util.Locale;

final class Export {
    private final MainActivity activity;
    private final String format, mime, base;
    private Uri target;
    private boolean allImages;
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
                    }
                }else{
                    Uri dest=target;
                    if(allImages){
                        Uri parent=DocumentsContract.buildDocumentUriUsingTree(target,DocumentsContract.getTreeDocumentId(target));
                        dest=DocumentsContract.createDocument(activity.getContentResolver(),parent,mime,filename());
                    }
                    try(OutputStream out=activity.getContentResolver().openOutputStream(dest,"wt")){out.write(bytes);}
                }
                if((pdf!=null||allImages) && ++index<activity.count)activity.runOnUiThread(this::request);
                else activity.finishTask("저장을 완료했습니다.");
            }catch(Exception e){
                if(pdf!=null)pdf.close();
                activity.finishTask("저장하지 못했습니다. 저장 공간과 위치를 확인해 주세요.");
            }
        });
    }
}
