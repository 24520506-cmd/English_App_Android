// Capture only the fields shown in the video. No raw request or response logs.
const newman=require('newman'),fs=require('fs')
const rows=[]
newman.run({
  collection:require('./01-Auto.postman_collection.json'),
  environment:require('./English-QA.postman_environment.json'),
  reporters:[],timeoutRequest:20000,bail:true
},(err,s)=>{
  if(err||s.run.failures.length||rows.length!==64||rows.some(r=>!r.pass)){
    console.error('Incomplete run',rows.length,s?.run.stats.assertions)
    process.exitCode=1
    return
  }
  fs.writeFileSync(require('node:path').join(__dirname,'video-evidence.json'),JSON.stringify(rows,null,2))
  console.log(s.run.stats.requests,s.run.stats.assertions)
}).on('request',(err,x)=>{
  if(err)return
  const r=x.response,n=rows.length+1
  let j={}
  if(r.headers.get('Content-Type')?.includes('json'))j=r.json()
  const row={n,name:x.item.name,method:x.request.method,path:x.item.request.url.toString().replace('{{qa_base}}','').replace(/\{\{qa_(\w+)\}\}/g,'{$1}'),
    code:r.code,ms:r.responseTime,requestId:r.headers.get('x-request-id'),pass:false}
  if(n===1)row.data={topics:j.topics.filter(t=>t.id==='feelings').map(t=>({id:t.id,label:t.label}))}
  if(n===2)row.data={bands:j.bands.filter(t=>t.id==='5_5_6_0').map(t=>({id:t.id,label:t.label}))}
  if(n===10)row.data={profile:{display_name:j.profile.display_name}}
  if(n===12)row.data={band:j.band,topic_ids:j.topic_ids}
  if(n===17)row.data={enabled:j.enabled}
  if(n===21)row.data={'Content-Type':r.headers.get('Content-Type'),bytes:r.stream.length}
  if(n===47)row.data={status:j.status}
  if(n===48)row.data={status:j.status||j.job?.status||j.feedback?.status}
  rows.push(row)
}).on('assertion',(err,x)=>{if(rows.length)rows[rows.length-1].pass=!err&&!x.error&&!x.skipped})
