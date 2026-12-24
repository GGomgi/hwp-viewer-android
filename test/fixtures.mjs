import {readFileSync,writeFileSync,mkdirSync} from 'node:fs';
import assert from 'node:assert/strict';
import init,{HwpDocument} from '@rhwp/core';
globalThis.measureTextWidth=(_,s)=>s.length*12;
await init({module_or_path:readFileSync('node_modules/@rhwp/core/rhwp_bg.wasm')});
const doc=HwpDocument.createEmpty();
doc.createBlankDocument();
const title='한눈 HWP · 첫 번째 페이지';
doc.insertText(0,0,0,title);
doc.insertPageBreak(0,0,title.length);
doc.insertText(0,1,0,'두 번째 페이지입니다. 12345');
mkdirSync('build',{recursive:true});
for (const [ext,buf] of [['hwp',doc.exportHwp()],['hwpx',doc.exportHwpx()]]) {
  const check=new HwpDocument(buf);
  console.log(ext,buf.length,check.pageCount());
  assert.equal(check.pageCount(),2);
  assert.match(check.renderPageSvg(0).replace(/<[^>]*>|\s/g,""),/한눈/);
  assert.match(check.renderPageSvg(1).replace(/<[^>]*>|\s/g,""),/12345/);
  writeFileSync('build/sample.'+ext,buf);
  check.free();
}
doc.free();


