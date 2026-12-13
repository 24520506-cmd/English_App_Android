// Explicit opt-in: creates a disposable learner and writes only its own data.
const newman = require('newman')
const {randomBytes,randomUUID} = require('node:crypto')
const fs = require('node:fs')
const path = require('node:path')
if (!process.argv.includes('--create-test-user')) process.exit(1)
const username='qa'+randomBytes(6).toString('hex')
const password=()=>randomBytes(14).toString('hex')+'Za2!'
let pass=password(), token, failed=0
const report=path.join(__dirname,'reports','results-'+username+'.tsv')
fs.mkdirSync(path.dirname(report),{recursive:true})
const log=(...fields)=>{
  console.log(...fields)
  fs.appendFileSync(report,fields.join('\t')+'\n')
}
log('UTC','method','path','status','ms','request_id','check')
async function call(method,path,data,check,auth=true){
  if(auth&&!token) throw Error('missing session')
  const header=auth?[{key:'Authorization',value:'Bearer '+token}]:[]
  const request={method,url:'https://doangay.duckdns.org/api/v1/'+path,header}
  if(data!==undefined){
    header.push({key:'Content-Type',value:'application/json'})
    request.body={mode:'raw',raw:JSON.stringify(data)}
  }
  const collection={info:{name:'Android QA',schema:'https://schema.getpostman.com/json/collection/v2.1.0/collection.json'},item:[{name:path,request}]}
  const r=await new Promise(resolve=>newman.run({collection,reporters:[],ignoreRedirects:true,timeoutRequest:20000},
    (e,s)=>resolve(s?.run.executions[0]?.response)))
  let j
  try{j=r?.json()}catch{}
  let ok=r?.code>=200&&r.code<300
  try{ok=ok&&(check?!!check(j,r):!j?.error)}catch{ok=false}
  if(!ok) failed++
  if(!ok && path.startsWith('me/lessons/')) console.log('Lesson error',j?.error?.message)
  log(new Date().toISOString(),method,path,r?.code||0,r?.responseTime||0,r?.headers.get('x-request-id')||'-',ok?'PASS':j?.error?.code||'CHECK')
  return ok?j||true:null
}
const get=(p,c)=>call('GET',p,undefined,c|| (j=>j&&typeof j==='object'))
const post=(p,b,c)=>call('POST',p,b,c)
const put=(p,b)=>call('PUT',p,b)
const login=async()=>{
  const result=await call('POST','auth/login',{username,password:pass,device_label:'Newman QA',platform:'android'},j=>j.access_token&&j.refresh_token,false)
  if(!result) throw Error('login')
  token=result.access_token
  return result
}
function values(obj,key){
  if(!obj||typeof obj!=='object') return []
  return Object.entries(obj).flatMap(([k,v])=>k===key?[v]:values(v,key))
}
const id=v=>typeof v==='string'&&/^[a-zA-Z0-9_.-]+$/.test(v)&&v!=='.'&&v!=='..'
async function main(){
  console.log(username)
  const topics=await call('GET','topics',undefined,j=>j.topics.length,false)
  const bands=await call('GET','bands',undefined,j=>j.bands.length,false)
  const band=bands.bands[0].id, topic=topics.topics[0].id
  if(!id(band)||!id(topic)) return
  if(!await call('POST','users',{username,password:pass,email:username+'@example.com'},j=>j.user_id,false)) return
  const session=await login()
  await get('auth/session',j=>j.session.session_id===session.session.session_id)
  await post('me/activity')
  const fresh=await call('POST','auth/refresh',{refresh_token:session.refresh_token},j=>j.access_token&&j.refresh_token,false)
  if(fresh) token=fresh.access_token
  await get('me/profile',j=>j.user_id===session.user.user_id)
  await call('PATCH','me/profile',{display_name:'QA Learner'})
  await get('me/profile',j=>j.profile.display_name==='QA Learner')
  await put('me/preferences',{band,topic_ids:[topic]})
  await get('me/preferences',j=>j.band===band&&j.topic_ids.includes(topic))
  await get('me/sessions')
  await get('me/public-name')
  await put('me/public-name',{display_name:null})
  await get('me/review-reminders')
  await put('me/review-reminders',{enabled:false})
  await get('me/review-reminders',j=>j.enabled===false)
  const filter='band='+band+'&topic='+topic
  const lessons=await get('lessons?'+filter)
  const catalog=await get('me/catalog?'+filter+'&page=0&size=100')
  const content=values([catalog,lessons],'content_id').find(id)
  if(!content) throw Error('No lesson')
  await learn(content)
  for(const path of ['me/learning/history?page=0&size=10','me/reviews','me/review-history?page=0&size=10','me/progress',
    ...['week','month','all_time'].map(p=>'me/ranking?period='+p+'&page=0&size=50')]) await get(path)
  if(process.argv.includes('--lesson')) return
  const next=password()
  if(await post('me/security/password-change',{current_password:pass,new_password:next})) {
    pass=next
    await login()
  }
  const other=await login()
  await login()
  if(id(other.session.session_id)) await call('DELETE','me/sessions/'+other.session.session_id)
  await post('me/sessions/revoke-all')
  await login()
}
async function learn(content){
  const path='lessons/'+content, base='me/'+path
  const detail=await get(path)
  const audio=(_,r)=>r.stream.length>0&&/^audio\//.test(r.headers.get('Content-Type'))
  await get(path+'/audio',audio)
  const progress=await get(base+'/progress')
  const stage=values(progress,'stage_id').find(id)
  if(stage) await put(base+'/progress/'+stage,{completed:false})
  const start=await post(base+'/attempts',{})
  const aid=values(start,'attempt_id').find(id)
  if(!aid) return
  const a=base+'/attempts/'+aid
  const attempt=await get(a)
  const lesson=[detail,detail?.lesson,detail?.content,attempt?.lesson].find(x=>x?.listening?.questions)
  if(!lesson){console.log(Object.keys(detail||{}));throw Error('lesson shape')}
  const {vocabulary,listening,writing}=lesson
  console.log('Items',vocabulary.length,listening.questions.length,writing.length)
  for(const {item_id} of vocabulary){
    if(!id(item_id)||!await put(a+'/vocabulary/'+item_id,{seen:true})) throw Error('vocab')
  }
  const asset=listening.audio_asset_id
  let bytes
  if(!id(asset)||!await get(path+'/audio-assets/'+asset+'?attempt_id='+aid,(j,r)=>{
    bytes=r.stream
    return audio(j,r)
  })) throw Error('audio')
  const decoded=require('node:child_process').spawnSync('ffmpeg.exe',
    ['-v','error','-i','pipe:0','-map','0:a:0','-ar','8000','-ac','1','-f','s16le','pipe:1'],
    {input:bytes,maxBuffer:32000000,timeout:30000,windowsHide:true})
  if(decoded.status!==0||!decoded.stdout.length) throw Error('decode')
  const played_ms=Math.round(decoded.stdout.length/16)
  console.log('Decoded audio ms',played_ms)
  if(!await post(a+'/listening/audio-completions',{audio_asset_id:asset,played_ms})) return
  const answers=listening.questions.map(q=>({question_id:q.question_id,answer:q.options?.[0]||'happy'}))
  for(const {question_id,answer} of answers){
    if(!id(question_id)||!await put(a+'/listening/drafts/'+question_id,{answer})) return
  }
  await get(a)
  if(!await post(a+'/listening/submissions',{answers,idempotency_key:randomUUID()})) return
  const texts=[]
  for(const {prompt_id,target_item_id} of writing){
    const word=vocabulary.find(v=>v.item_id===target_item_id)?.headword||'happy'
    const text='I felt '+word+' after talking to my friends about our plans for the weekend.'
    if(!id(prompt_id)||!await put(a+'/writing/drafts/'+prompt_id,{text})) return
    texts.push({prompt_id,text})
  }
  await get(a)
  if(!await post(a+'/writing/submissions',{answers:texts,idempotency_key:randomUUID(),timezone_id:'Asia/Ho_Chi_Minh',utc_offset_seconds:25200})) return
  const final=await get(a)
  console.log('Attempt status',final?.status,final?.attempt?.status)
  const feedback=await get('me/learning/attempts/'+aid+'/writing-feedback')
  console.log('Feedback status',values(feedback,'status').slice(0,6))
  const reviews=await get('me/reviews')
  console.log('Review status',values(reviews,'status').slice(0,6))
  if(values(reviews,'source_attempt_id').includes(aid)){
    const review=await post('me/reviews/'+aid)
    const rid=values(review,'review_attempt_id').find(id)
    if(rid) await get('me/reviews/attempts/'+rid)
  }
}
main().catch(e=>{console.error('Stopped',e.name,e.stack.split('\n')[1]);failed++}).finally(async()=>{
  if(token) await post('auth/logout')
  console.log(report,'checks to review',failed)
  process.exitCode=failed?1:0
})
