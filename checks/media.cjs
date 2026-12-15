// Exercise the bundled scanner against local DOM fixtures without visiting external sites.
const vm = require('node:vm')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const src = fs.readFileSync(__dirname+'/../app/src/main/assets/js/media.js','utf8')
const items=[]
const video = {tagName:'VIDEO',duration:42.8,videoWidth:1920,videoHeight:1080,currentSrc:'https://cdn.example.org/first.mp4'}
const doc = {
  title:'Video mẫu', baseURI:'https://example.org/post',
  querySelectorAll:q=>q.startsWith('video') ? [video,{tagName:'VIDEO',currentSrc:'blob:test'}] :
    [{tagName:'A',href:'/a.m3u8?q=1'},{tagName:'A',href:'/b.mpd'},{tagName:'A',href:'/help'},{tagName:'META',content:'https://cdn.example.org/file.webm'}],
  addEventListener:()=>{}
}
const ctx={window:{},document:doc,URL,setInterval:()=>{},NovaBridge:{onMedia:x=>items.push(JSON.parse(x))}}
vm.runInNewContext(src,ctx)
assert.deepEqual(items.map(m=>m.url),['https://cdn.example.org/first.mp4','https://example.org/a.m3u8?q=1','https://example.org/b.mpd','https://cdn.example.org/file.webm'])
assert.equal(items[0].duration,42.8)
assert.equal(items[0].width,1920)
video.currentSrc='https://cdn.example.org/second.mp4'
items.length=0
vm.runInNewContext(src,ctx)
assert.equal(items[0].url,video.currentSrc)
console.log('OK: MP4, HLS, DASH, WebM, ignore blob and non-media links, rescan')
