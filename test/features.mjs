import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {runInNewContext} from 'node:vm';
import {notices} from '../scripts/notices.mjs';

test('the latest announcement matches the APK and contains only user-facing changes',()=>{
  const changes=readFileSync('CHANGELOG.md','utf8');
  const version=JSON.parse(readFileSync('package.json','utf8')).version;
  const data=notices(changes,version);
  assert.equal(data[0].version,version);
  assert.ok(data.length>=3);
  assert.ok(data.every(entry=>entry.body.length>0));
  assert.equal(data.some(entry=>entry.body.join('').includes('.apk')),false);
  assert.throws(()=>notices(changes,'0.0.0'));
});

test('home renders document names as text, opens by index and hides cleared history',()=>{
  const element=()=>({
    children:[],classList:{toggle(){}},getContext(){},setAttribute(){},
    append(...kids){this.children.push(...kids);},replaceChildren(){this.children=[];}
  });
  const elements={};
  let chosen;
  const ctx={
    document:{querySelector:id=>elements[id]??=element(),createElement:element},
    window:{},addEventListener(){},visualViewport:null,init:async()=>{},
    Reader:{ready(){},reopen:index=>chosen=index,clearRecent:()=>chosen='clear'}
  };
  runInNewContext(readFileSync('app/assets/viewer.js','utf8').replace(/^import .*?;\s*/,''),ctx);
  ctx.window.showRecent(['한국어.hwp','<b>memo</b>.HWPX']);
  const rows=elements['#list'].children;
  assert.equal(elements['#recent'].hidden,false);
  assert.equal(rows[1].children[0].textContent,'HWPX');
  assert.equal(rows[1].children[1].textContent,'<b>memo</b>.HWPX');
  rows[1].onclick();
  assert.equal(chosen,1);
  elements['#clear'].onclick();
  assert.equal(chosen,'clear');
  ctx.window.showRecent([]);
  assert.equal(elements['#list'].children.length,0);
  assert.equal(elements['#recent'].hidden,true);
});
