import { createPrivateKey,sign } from 'node:crypto';
import notificationTranslations from './notification-translations.json' with { type: 'json' };
const b64=value=>Buffer.from(JSON.stringify(value)).toString('base64url');
const notificationTemplates = Object.fromEntries(Object.entries(notificationTranslations).map(([languageTag, translations]) => [
 languageTag,
 Object.entries(translations).map(([source, translated]) => {
  const captures=[];let cursor=0,pattern='';
  for(const match of source.matchAll(/\{\{(\d+)\}\}/g)){
   pattern+=source.slice(cursor,match.index).replace(/[.*+?^${}()|[\]\\]/g,'\\$&')+'([\\s\\S]*?)';
   captures.push(Number(match[1]));cursor=match.index+match[0].length;
  }
  pattern+=source.slice(cursor).replace(/[.*+?^${}()|[\]\\]/g,'\\$&');
  return{source,translated,pattern:new RegExp(`^${pattern}$`),captures};
 })
]));
export function localizeNotification(notification,languageTag){
 const translations=notificationTranslations[languageTag]??(languageTag==='tr-TR'?{}:notificationTranslations['en-US']);
 const templates=notificationTemplates[languageTag]??(languageTag==='tr-TR'?[]:notificationTemplates['en-US']);
 const localize=value=>{
  if(typeof value!=='string')return value;
  if(translations?.[value])return translations[value];
  for(const template of templates??[]){
   const match=template.pattern.exec(value);if(!match)continue;
   const values=new Map(template.captures.map((index,capture)=>[index,match[capture+1]]));
   return template.translated.replace(/\{\{(\d+)\}\}/g,(token,index)=>values.get(Number(index))??token);
  }
  return value;
 };
 return{...notification,title:localize(notification.title),body:localize(notification.body)};
}
export function apnsToken(config,now=Date.now()){
 const unsigned=`${b64({alg:'ES256',kid:config.apnsKeyId})}.${b64({iss:config.apnsTeamId,iat:Math.floor(now/1000)})}`;
 return `${unsigned}.${sign('sha256',Buffer.from(unsigned),{key:createPrivateKey(config.apnsPrivateKey.replace(/\\n/g,'\n')),dsaEncoding:'ieee-p1363'}).toString('base64url')}`;
}
export function apnsPayload(notification){return{aps:{alert:{title:notification.title,body:notification.body},sound:'default'},destination:notification.destination,targetId:notification.targetId,notificationId:notification.notificationId};}
/** What APNs' answer means. Only a token Apple calls dead is invalidated; a wrong topic, key or rate limit says nothing about the device, so those fail loudly with their reason. A sandbox/production mix-up comes back as BadDeviceToken and cannot be told apart from a dead token. */
export function apnsOutcome(status,body=''){
 if(status===200)return{sent:true};
 let reason='';try{reason=String(JSON.parse(body).reason??'').replace(/[^A-Za-z]/g,'').slice(0,40);}catch{}
 if(status===410||(status===400&&reason==='BadDeviceToken'))return{invalid:true};
 throw new Error(reason?`APNS_${status}_${reason}`:`APNS_${status}`);
}
export async function sendApns(config,device,notification,jobId){
 if(!/^[a-fA-F0-9]{64,200}$/.test(device.token))return{invalid:true};
 const h2Spec=['node','http2'].join(':');
 const {connect}=await import(h2Spec);
 const session=connect(config.apnsSandbox?'https://api.sandbox.push.apple.com':'https://api.push.apple.com');
 try{return await new Promise((resolve,reject)=>{
  let request;const timer=setTimeout(()=>{request?.close();reject(new Error('APNS_TIMEOUT'));},8000);
  session.once('error',error=>{clearTimeout(timer);reject(error);});
  request=session.request({':method':'POST',':path':`/3/device/${device.token}`,authorization:`bearer ${apnsToken(config)}`,'apns-topic':config.apnsBundleId,'apns-push-type':'alert','apns-priority':'10','apns-id':jobId});
  let status=0,body='';request.on('response',headers=>{status=Number(headers[':status']);});request.setEncoding('utf8');request.on('data',chunk=>{if(body.length<2048)body+=chunk;});request.once('error',error=>{clearTimeout(timer);reject(error);});
  request.on('end',()=>{clearTimeout(timer);try{resolve(apnsOutcome(status,body));}catch(error){reject(error);}});request.end(JSON.stringify(apnsPayload(notification)));
 });}finally{session.close();}
}
let cachedGoogleToken=null;
async function googleToken(config,fetcher){
 if(cachedGoogleToken?.email===config.fcmClientEmail&&cachedGoogleToken.expires>Date.now()+60000)return cachedGoogleToken.token;
 const now=Math.floor(Date.now()/1000),unsigned=`${b64({alg:'RS256',typ:'JWT'})}.${b64({iss:config.fcmClientEmail,scope:'https://www.googleapis.com/auth/firebase.messaging',aud:'https://oauth2.googleapis.com/token',iat:now,exp:now+3600})}`;
 const assertion=`${unsigned}.${sign('RSA-SHA256',Buffer.from(unsigned),config.fcmPrivateKey.replace(/\\n/g,'\n')).toString('base64url')}`;
 const response=await fetcher('https://oauth2.googleapis.com/token',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams({grant_type:'urn:ietf:params:oauth:grant-type:jwt-bearer',assertion}),signal:AbortSignal.timeout(8000),redirect:'error'});
 if(!response.ok)throw new Error('FCM_AUTH_REJECTED');const value=await response.json();if(typeof value.access_token!=='string')throw new Error('FCM_AUTH_INVALID');
 cachedGoogleToken={email:config.fcmClientEmail,token:value.access_token,expires:Date.now()+Math.min(Number(value.expires_in)||3000,3600)*1000};return value.access_token;
}
export async function sendFcm(config,device,notification,fetcher=fetch){
 const token=await googleToken(config,fetcher);
 const response=await fetcher(`https://fcm.googleapis.com/v1/projects/${encodeURIComponent(config.fcmProjectId)}/messages:send`,{method:'POST',headers:{Authorization:`Bearer ${token}`,'Content-Type':'application/json'},body:JSON.stringify({message:{token:device.token,notification:{title:notification.title,body:notification.body},data:{destination:notification.destination??'ACCOUNT',targetId:notification.targetId??'',notificationId:notification.notificationId??''},android:{notification:{channel_id:'matchora_activity'}}}}),signal:AbortSignal.timeout(8000),redirect:'error'});
 if(response.ok)return{sent:true};const error=await response.json().catch(()=>({}));
 // A malformed registration token can never work; a wrong project, key or payload says nothing about the device.
 if(error.error?.details?.some(d=>d.errorCode==='UNREGISTERED')||(response.status===400&&/registration token/i.test(String(error.error?.message??''))))return{invalid:true};throw new Error(`FCM_${response.status}`);
}
export const apnsConfigured=config=>!!(config.apnsKeyId&&config.apnsTeamId&&config.apnsPrivateKey&&config.apnsBundleId);
export const fcmConfigured=config=>!!(config.fcmProjectId&&config.fcmClientEmail&&config.fcmPrivateKey);
export const nativePushConfigured=config=>apnsConfigured(config)||fcmConfigured(config);
