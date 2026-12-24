import init, {HwpDocument} from './rhwp.js';

const home = document.querySelector('#home');
const pages = document.querySelector('#pages');
document.querySelector('#open').onclick = () => Reader.open(false);
document.querySelector('#folder').onclick = () => Reader.open(true);
document.querySelector('#clear').onclick = () => Reader.clearRecent();
window.showRecent = names => {
  const list = document.querySelector('#list');
  list.replaceChildren();
  home.classList.toggle('has-recent',names.length>0);
  document.querySelector('#recent').hidden = !names.length;
  names.forEach((name,index)=>{
    const row = document.createElement('button');
    const badge = document.createElement('b');
    const label = document.createElement('span');
    const ext = name.slice(name.lastIndexOf('.')+1).toLowerCase();
    badge.className=ext;
    badge.textContent=ext.toUpperCase();
    badge.setAttribute('aria-hidden','true');
    label.textContent=name;
    row.append(badge,label);
    row.onclick=()=>Reader.reopen(index);
    list.append(row);
  });
};
const metrics = document.createElement('canvas').getContext('2d');
globalThis.measureTextWidth = (font, text) => {
  metrics.font = font;
  return metrics.measureText(text).width;
};
let doc, observer, current = 0;
function renderUrl(index) {
  // SVG is an image, never part of the privileged WebView DOM.
  const svg = doc.renderPageSvg(index);
  return URL.createObjectURL(new Blob([svg], {type:'image/svg+xml'}));
}
function detach(box) {
  const img = box.firstChild;
  if (img) {
    // Revoking a pending image can issue a late error after this page is reused.
    img.onerror = img.onload = null;
    box.replaceChildren();
    URL.revokeObjectURL(img.src);
    doc.releasePageCache(Number(box.dataset.index));
  }
}
function indicate() {
  if (!doc) return;
  const y = (visualViewport?.offsetTop || 0) + (visualViewport?.height || innerHeight) * 0.42;
  let lo=0, hi=pages.childElementCount-1;
  while (lo < hi) {
    const mid=(lo+hi)>>1;
    if (pages.children[mid].getBoundingClientRect().bottom < y) lo=mid+1;
    else hi=mid;
  }
  if (current !== lo) Reader.page(current=lo);
}
addEventListener('scroll',indicate,{passive:true});
visualViewport?.addEventListener('scroll',indicate);
visualViewport?.addEventListener('resize',indicate);

window.loadFile = async id => {
  try {
    const data = await fetch('/file/'+id,{cache:'no-store'}).then(r=>r.arrayBuffer());
    const next = new HwpDocument(new Uint8Array(data));
    const count = next.pageCount();
    if (!count || count>3000) throw Error('page count');
    next.setRenderCacheLimit(5);
    const fragment = document.createDocumentFragment();
    for(let i=0;i<count;i++){
      const {width,height} = JSON.parse(next.getPageInfo(i));
      if (!(width>0 && height>0)) throw Error('page size');
      const box = document.createElement('figure');
      box.style.aspectRatio = width+' / '+height;
      box.dataset.index = i;
      fragment.append(box);
    }
    observer?.disconnect();
    for (const box of pages.children) detach(box);
    doc?.free();
    doc=next;
    current=0;
    home.hidden=true;
    pages.replaceChildren(fragment);
    pages.hidden=false;
    scrollTo(0,0);
    observer=new IntersectionObserver(entries=>{
      for (const {target:box,isIntersecting} of entries) {
        if(!box.isConnected) continue;
        if (!isIntersecting) { detach(box); continue; }
        if(box.firstChild) continue;
        box.classList.remove('failed');
        try {
          const img = new Image();
          img.alt=(Number(box.dataset.index)+1)+'쪽';
          img.onerror=()=>{
            if (box.firstChild===img) box.classList.add('failed');
          };
          img.onload=()=>{
            if (box.firstChild===img) box.classList.remove('failed');
          };
          img.src=renderUrl(Number(box.dataset.index));
          box.append(img);
        } catch {box.classList.add('failed');}
      }
    },{rootMargin:'90% 0px'});
    for(const box of pages.children) observer.observe(box);
    Reader.loaded(id,count);
  } catch {Reader.loaded(id,0);}
};

window.exportPage = async (index,format) => {
  let url;
  try {
    const img = new Image();
    img.src=url=renderUrl(index);
    await img.decode();
    const canvas = document.createElement('canvas');
    const scale = Math.min(2.25, 3200/Math.max(img.naturalWidth,img.naturalHeight));
    canvas.width=Math.round(img.naturalWidth*scale);
    canvas.height=Math.round(img.naturalHeight*scale);
    const ctx=canvas.getContext('2d');
    ctx.fillStyle='#fff';
    ctx.fillRect(0,0,canvas.width,canvas.height);
    ctx.drawImage(img,0,0,canvas.width,canvas.height);
    const data=canvas.toDataURL(format==='jpg'?'image/jpeg':'image/png',0.94);
    Reader.encoded(index,data.split(',')[1]||'',img.naturalWidth,img.naturalHeight);
    canvas.width=0;
    doc.releasePageCache(index);
  } catch { Reader.encoded(index,'',0,0); }
  finally { if(url) URL.revokeObjectURL(url); }
};
init({module_or_path:'/rhwp_bg.wasm'}).then(()=>Reader.ready(true),()=>Reader.ready(false));
