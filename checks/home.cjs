// Run with Node, Playwright and a local Chromium executable.
const { chromium } = require('playwright')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const site = require('node:http').createServer((req,res) => {
    const file = req.url.slice(1)
    const types = new Map([['index.html','text/html'],['home.css','text/css'],['home.js','application/javascript']])
    if (!types.has(file)) { res.writeHead(404); return res.end() }
    res.setHeader('Content-Type', types.get(file))
    res.end(fs.readFileSync(path.join(__dirname, '../app/src/main/assets/home', file)))
})

async function check() {
    const browser = await chromium.launch({executablePath:process.env.CHROMIUM || '/usr/bin/chromium'})
    try {
        await new Promise(resolve => site.listen(0,'127.0.0.1',resolve))
        const page = await browser.newPage({hasTouch:true})
        const errors = []
        page.on('pageerror',error => errors.push(error.message))
        page.setDefaultTimeout(3000)
        await page.addInitScript(() => {
            window.calls = []
            window.NovaBridge = {home:(...args) => window.calls.push(args)}
        })
        for (const width of [170,320,390,600,900]) {
            await page.setViewportSize({width,height:710})
            await page.goto('http://127.0.0.1:'+site.address().port+'/index.html')
            await page.evaluate(dark => nova.render({
                dark, version:'1.3.0',signature:'Le Ha',collapsedShortcuts:false,collapsedNotes:false,
                strings:{subtitle:'0',search:'Tìm kiếm',shortcuts:'Lối tắt',notes:'Ghi chú',pairs:'Cặp tab',
                    arrange:'Sắp xếp',done:'Xong',addNote:'Thêm ghi chú',addShortcut:'Thêm lối tắt'},
                folders:['Công việc'],collections:[{folder:'Học tập',count:4}],
                notes:[{id:2,text:'<img src=x onerror=alert(1)>',time:Date.now()}],
                pairs:[{title:'Pair',id:4,vertical:true}],
                shortcuts:['Example','Work'].map((title,i)=>({id:i,title,url:'https://example.org/'+i,folder:i?'Công việc':''}))
            }), width<390)
            assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth),width)
            assert.equal(await page.locator('#notes img').count(),0)
            const click = label => page.getByText(label,{exact:true}).click()
            await click('Công việc')
            await click('Work')
            await click('Trang chính')
            await click('Gemini AI')
            await page.locator('#collections button').click()
            await page.locator('.note').click()
            await click('Pair')
            await page.locator('#q').fill('Trà xanh')
            await page.locator('#q').press('Enter')
            assert.deepEqual(await page.evaluate(()=>window.calls),[
                ['ready',''],['open','https://example.org/1'],['gemini',''],['collection','Học tập'],
                ['editNote','2'],['openPair','4'],['search','Trà xanh']
            ])
            console.log(width,'px OK')
        }
        assert.deepEqual(errors,[])
    } finally { site.close(); await browser.close() }
}
check().catch(err=>{console.error(err);process.exitCode=1})
