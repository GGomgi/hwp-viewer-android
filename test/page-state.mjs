import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {runInNewContext} from 'node:vm';
import test from 'node:test';

// Run the WebView's actual observer with controllable image load/error timing.
async function mount() {
  let observe;
  const failed = new Set();
  const box = {
    isConnected:true, style:{}, dataset:{},
    classList:{add:key=>failed.add(key),remove:key=>failed.delete(key)},
    append(img){ this.firstChild=img; },
    replaceChildren(){ this.firstChild=null; }
  };
  const pages={children:[],replaceChildren(){this.children=[box];}};
  const mock = {
    document:{
      querySelector:selector=>selector==='#pages'?pages:{},
      createElement:tag=>tag==='canvas'?{getContext:()=>({})}:box,
      createDocumentFragment:()=>({append(){}})
    },
    window:{}, Image:class {}, Blob, URL, visualViewport:null,
    addEventListener(){}, scrollTo(){},
    IntersectionObserver:class {constructor(fn){ observe=fn; } observe(){}},
    Reader:{ready(){},loaded(){}},
    init:async()=>{}, fetch:async()=>({arrayBuffer:()=>new ArrayBuffer(0)}),
    HwpDocument:class {
      pageCount(){return 1;}
      getPageInfo(){return '{"width":100,"height":140}';}
      setRenderCacheLimit(){}
      renderPageSvg(){return '<svg/>';}
      releasePageCache(){}
    }
  };
  const source=readFileSync('app/assets/viewer.js','utf8').replace(/^import .*?;\s*/, '');
  runInNewContext(source,mock);
  await mock.window.loadFile('sample');
  const show=isIntersecting=>observe([{target:box,isIntersecting}]);
  show(true);
  return {box,show,hasError:()=>failed.has('failed')};
}

test('a delayed error cannot cover a newly loaded page',async()=>{
  const {box,show,hasError}=await mount();
  const oldError=box.firstChild.onerror;
  show(false);
  show(true);
  box.firstChild.onload?.();
  oldError();
  assert.equal(hasError(),false);
  show(false);
});

test('real failures remain visible until retry and successful reload',async()=>{
  const {box,show,hasError}=await mount();
  box.firstChild.onerror();
  assert.equal(hasError(),true);
  show(false);
  show(true);
  assert.equal(hasError(),false);
  box.firstChild.onerror();
  assert.equal(hasError(),true);
  box.firstChild.onload();
  assert.equal(hasError(),false);
  show(false);
});
