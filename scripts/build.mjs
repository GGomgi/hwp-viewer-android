import {execFileSync} from 'node:child_process';
import {resolve,join} from 'node:path';
import {mkdirSync,cpSync,readFileSync,writeFileSync,readdirSync,mkdtempSync} from 'node:fs';
import {randomBytes} from 'node:crypto';
import {notices} from './notices.mjs';
const sdk=resolve(process.env.ANDROID_HOME||'.tools/sdk');
const platform=join(sdk,'platforms/android-36/android.jar');
const tools=join(sdk,'build-tools/36.0.0');
const windows=process.platform==='win32';
const run=(cmd,args,cwd=process.cwd(),env=process.env)=>execFileSync(cmd,args,{cwd,stdio:'inherit',env});
const tool=name=>join(tools,name+(windows?'.exe':''));
const java=name=>process.env.JAVA_HOME?join(process.env.JAVA_HOME,'bin',name+(windows?'.exe':'')):name;
const jar=name=>['-jar',join(tools,'lib',name+'.jar')];
const pkg=JSON.parse(readFileSync('package.json'));
const [major,minor,patch]=pkg.version.split('.').map(Number);
if(!/^\d{1,3}\.\d{1,2}\.\d{1,2}$/.test(pkg.version))throw Error('Use x.y.z with y,z below 100');
const code=major*10000+minor*100+patch;
mkdirSync('build',{recursive:true});
const dir=mkdtempSync(resolve('build/apk-'));
const p=name=>join(dir,name);
const assets=p('assets');
cpSync('app/assets',assets,{recursive:true});
writeFileSync(join(assets,'releases.json'),JSON.stringify(notices(readFileSync('CHANGELOG.md','utf8'),pkg.version)));
for(const name of ['rhwp.js','rhwp_bg.wasm','LICENSE','notices'])
  cpSync('node_modules/@rhwp/core/'+name,join(assets,name),{recursive:true});
run(tool('aapt2'),['compile','--dir','app/res','-o',p('res.zip')]);
run(tool('aapt2'),['link','-I',platform,'--manifest','app/AndroidManifest.xml','--min-sdk-version','28',
  '--target-sdk-version','36','--version-code',String(code),'--version-name',pkg.version,'-A',assets,
  '-o',p('base.apk'),p('res.zip')]);
mkdirSync(p('classes'));
run(java('javac'),['-encoding','UTF-8','-source','8','-target','8','-Xlint:-options','-bootclasspath',platform,
  '-classpath',join(tools,'core-lambda-stubs.jar'),'-d',p('classes'),...readdirSync('app/java').filter(s=>s.endsWith('.java')).map(s=>'app/java/'+s)]);
run(java('jar'),['cf',p('app.jar'),'-C',p('classes'),'.']);
run(java('java'),['-cp',join(tools,'lib/d8.jar'),'com.android.tools.r8.D8','--release','--lib',platform,'--min-api','28','--output',dir,p('app.jar')]);
run(tool('aapt'),['add','base.apk','classes.dex'],dir);
run(tool('zipalign'),['-f','4',p('base.apk'),p('aligned.apk')]);
const release=!!process.env.APK_KEYSTORE;
const dest=resolve('build/hannun-'+pkg.version+(release?'':'-dev')+'.apk');
const key=release?process.env.APK_KEYSTORE:p('dev.p12');
const env={...process.env};
if(!release){
  env.APK_PASSWORD=randomBytes(32).toString('base64');
  run(java('keytool'),['-genkeypair','-keystore',key,'-storepass:env','APK_PASSWORD','-alias','test','-keyalg','RSA','-validity','365','-dname','CN=Local Test'],dir,env);
}
run(java('java'),[...jar('apksigner'),'sign','--ks',key,'--ks-pass','env:APK_PASSWORD','--out',dest,p('aligned.apk')],dir,env);
run(java('java'),[...jar('apksigner'),'verify','--verbose','--print-certs',dest]);
console.log(dest);
