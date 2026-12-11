import test from 'node:test';
import assert from 'node:assert/strict';
import sharp from 'sharp';
import { createHash } from 'node:crypto';
import { fixture } from './helpers.mjs';
import { startOAuth,finishOAuth } from '../src/oauth.mjs';
import { SupabaseMediaStore,cleanMedia } from '../src/storage.mjs';
import { sendOtpSms } from '../src/sms.mjs';
import { mailConfigured,otpEmail,sendOtpEmail } from '../src/mail.mjs';
import { reviewSignIn } from '../src/auth.mjs';

test('OAuth binds the callback to a private client secret and PKCE verifier; replay fails',async t=>{
 const f=await fixture(t);f.config.userInfoUrl='https://project.supabase.co/auth/v1/user';f.config.authPublicKey='public-key';
 const calls=[];f.auth.request=async(url,options)=>{calls.push({url,options});if(url.includes('/token?'))return Response.json({access_token:'verified-token-0123456789'});return Response.json({id:'trusted-external-user',email:'user@example.invalid',email_confirmed_at:'today'});};
 const flow=await startOAuth(f.auth,{provider:'apple'},'test'),url=new URL(flow.url);
 assert.equal(url.searchParams.get('provider'),'apple');assert.ok(!flow.url.includes(flow.clientSecret));
 await assert.rejects(finishOAuth(f.auth,{flowId:flow.flowId,clientSecret:'a'.repeat(64),code:'auth-code-123'}),e=>e.code==='OAUTH_EXPIRED');
 const session=await finishOAuth(f.auth,{flowId:flow.flowId,clientSecret:flow.clientSecret,code:'auth-code-123'});
 const body=JSON.parse(calls[0].options.body);assert.equal(body.auth_code,'auth-code-123');
 assert.equal(createHash('sha256').update(body.code_verifier).digest('base64url'),url.searchParams.get('code_challenge'));
 assert.equal((await f.auth.actor(session.accessToken)).id,session.userId);
 await assert.rejects(finishOAuth(f.auth,{flowId:flow.flowId,clientSecret:flow.clientSecret,code:'auth-code-123'}),e=>e.code==='OAUTH_EXPIRED');
});
test('expired OAuth requests and unavailable providers cannot create sessions',async t=>{
 const f=await fixture(t);await assert.rejects(startOAuth(f.auth,{provider:'google'},'test'),e=>e.code==='AUTH_NOT_CONFIGURED');
 f.config.userInfoUrl='https://project.supabase.co/auth/v1/user';f.config.authPublicKey='public';
 const flow=await startOAuth(f.auth,{provider:'google'},'test');f.advance(301000);
 await assert.rejects(finishOAuth(f.auth,{flowId:flow.flowId,clientSecret:flow.clientSecret,code:'code-012345'}),e=>e.code==='OAUTH_EXPIRED');
});
test('X sign-in is offered and accepted only once it is switched on',async t=>{
 const f=await fixture(t);f.config.userInfoUrl='https://project.supabase.co/auth/v1/user';f.config.authPublicKey='public';
 assert.equal((await f.service.configuration()).auth.x,false);
 await assert.rejects(startOAuth(f.auth,{provider:'x'},'test'),e=>e.code==='INVALID_INPUT');
 f.config.xSignIn=true;
 assert.equal((await f.service.configuration()).auth.x,true);
 const flow=await startOAuth(f.auth,{provider:'x'},'test');
 assert.equal(new URL(flow.url).searchParams.get('provider'),'x');
 // Other names for the same service stay refused: only the provider that is actually connected is accepted.
 await assert.rejects(startOAuth(f.auth,{provider:'twitter'},'test'),e=>e.code==='INVALID_INPUT');
 // Switched on while the social sign-in service itself is not connected: still not offered.
 f.config.authPublicKey=undefined;assert.equal((await f.service.configuration()).auth.x,false);
});
test('the X switch is read from the environment and is off unless it says true',async()=>{
 const {configFromEnv}=await import('../src/config.mjs');
 assert.equal(configFromEnv({}).xSignIn,false);
 assert.equal(configFromEnv({X_SIGN_IN_ENABLED:'1'}).xSignIn,false);
 assert.equal(configFromEnv({X_SIGN_IN_ENABLED:'true'}).xSignIn,true);
});
test('a sign-in service user without an e-mail address, as X may give, still signs in and gets no address suggested',async t=>{
 const f=await fixture(t);Object.assign(f.config,{userInfoUrl:'https://project.supabase.co/auth/v1/user',authPublicKey:'public-key',xSignIn:true});
 f.auth.request=async url=>url.includes('/token?')?Response.json({access_token:'verified-token-0123456789'}):Response.json({id:'x-user-without-mail',user_metadata:{name:'Deniz Örnek',user_name:'deniz_ornek'}});
 const flow=await startOAuth(f.auth,{provider:'x'},'test');
 const session=await finishOAuth(f.auth,{flowId:flow.flowId,clientSecret:flow.clientSecret,code:'auth-code-123'});
 assert.equal((await f.auth.actor(session.accessToken)).id,session.userId);
 assert.deepEqual(session.profileHints,{name:'Deniz Örnek',email:'',phone:''});
});
const emailSignIn=f=>{Object.assign(f.config,{emailSignIn:true,mailHost:'smtp.example.invalid',mailPort:'465',mailUser:'sender@example.invalid',mailPassword:'test-only-password',mailFrom:'sender@example.invalid',mailFromName:'Matchora'});const sent=[];f.auth.mail=async(config,to,code,minutes)=>{sent.push({to,code,minutes});};return sent;};
test('e-mail sign-in mails its own code under the Matchora name and signs in with the proven address',async t=>{
 const f=await fixture(t),address='player@example.invalid';
 assert.equal((await f.service.configuration()).auth.email,false);
 // Switched off, the routes do not exist; switched on without a mail sender, sign-in is not offered.
 await assert.rejects(f.auth.startEmailOtp({email:address},'test'),e=>e.code==='NOT_FOUND'&&e.status===404);
 await assert.rejects(f.auth.verifyEmailOtp({challengeId:'0123456789',email:address,code:'123456'}),e=>e.code==='NOT_FOUND');
 f.config.emailSignIn=true;assert.equal((await f.service.configuration()).auth.email,false);
 await assert.rejects(f.auth.startEmailOtp({email:address},'test'),e=>e.code==='AUTH_NOT_CONFIGURED'&&e.status===503);
 const sent=emailSignIn(f);assert.equal((await f.service.configuration()).auth.email,true);
 // The auth service shared with other apps is never asked to send or check anything.
 f.auth.request=async()=>{throw new Error('the auth service must not be called');};
 for(const email of ['not-an-address','a@b','two@@example.invalid','spa ce@example.invalid','line\nbreak@example.invalid',42])await assert.rejects(f.auth.startEmailOtp({email},'test'),e=>e.code==='INVALID_EMAIL');
 assert.equal(sent.length,0);
 const challenge=await f.auth.startEmailOtp({email:' Player@Example.invalid '},'test');
 assert.deepEqual(Object.keys(challenge).sort(),['challengeId','expiresAt','resendAfterSeconds']);
 assert.equal(sent.length,1);assert.equal(sent[0].to,address);assert.match(sent[0].code,/^\d{6}$/);assert.equal(sent[0].minutes,10);
 // Only a hash of the address is kept with the challenge and the rate limits; the code itself is never stored.
 const row=await f.store.get('SELECT identity,code_hash FROM auth_challenges WHERE id=?',[challenge.challengeId]);
 assert.match(row.identity,/^email:[a-f0-9]{64}$/);assert.ok(!row.code_hash.includes(sent[0].code));
 assert.ok(!(await f.store.all('SELECT bucket FROM rate_limits')).some(limit=>limit.bucket.includes('player')));
 const attempt=(code,email=address)=>f.auth.verifyEmailOtp({challengeId:challenge.challengeId,email,code});
 const wrong=sent[0].code==='000000'?'111111':'000000';
 await assert.rejects(attempt(sent[0].code,'other@example.invalid'),e=>e.code==='OTP_EXPIRED');
 await assert.rejects(attempt(wrong),e=>e.code==='OTP_INVALID');
 await assert.rejects(attempt(Number(sent[0].code)),e=>e.code==='INVALID_INPUT');
 // The phone code checks can never accept an e-mail challenge, even with the right code.
 await assert.rejects(f.auth.verifyOtp({challengeId:challenge.challengeId,code:sent[0].code}),e=>e.code==='OTP_INVALID');
 await assert.rejects(f.auth.verifyContact(f.host,{challengeId:challenge.challengeId,code:sent[0].code}),e=>e.code==='OTP_EXPIRED');
 assert.equal(await f.store.get("SELECT id FROM users WHERE subject LIKE 'phone:email:%'"),undefined);
 const session=await attempt(sent[0].code);
 assert.equal((await f.auth.actor(session.accessToken)).id,session.userId);assert.deepEqual(session.profileHints,{name:'',email:address,phone:''});
 const user=await f.store.get('SELECT subject,email,phone,role FROM users WHERE id=?',[session.userId]);
 assert.deepEqual({...user},{subject:`email:${address}`,email:address,phone:null,role:'user'});
 await assert.rejects(attempt(sent[0].code),e=>e.code==='OTP_EXPIRED');
 // Signing in again reaches the same account.
 const again=await f.auth.startEmailOtp({email:address},'test');
 assert.equal((await f.auth.verifyEmailOtp({challengeId:again.challengeId,email:address,code:sent[1].code})).userId,session.userId);
});
test('e-mail codes cannot be guessed without limit and a failed mail leaves no usable challenge',async t=>{
 const f=await fixture(t),sent=emailSignIn(f),address='guess@example.invalid';
 const verify=(challenge,code,email=address)=>f.auth.verifyEmailOtp({challengeId:challenge.challengeId,email,code});
 const other=code=>code==='111111'?'222222':'111111';
 // Five wrong codes close the challenge, even for the right code afterwards.
 const guessed=await f.auth.startEmailOtp({email:address},'test');
 for(let i=0;i<5;i++)await assert.rejects(verify(guessed,other(sent[0].code)),e=>e.code==='OTP_INVALID');
 await assert.rejects(verify(guessed,sent[0].code),e=>e.code==='OTP_EXPIRED');
 // A new code closes the earlier challenge.
 const earlier=await f.auth.startEmailOtp({email:address},'test'),latest=await f.auth.startEmailOtp({email:address},'test');
 await assert.rejects(verify(earlier,sent[1].code),e=>e.code==='OTP_EXPIRED');
 // The third request in a quarter of an hour is the last, and a code ends after ten minutes.
 await assert.rejects(f.auth.startEmailOtp({email:address},'test'),e=>e.code==='RATE_LIMITED'&&e.status===429);
 f.advance(10*60000+1);
 await assert.rejects(verify(latest,sent[2].code),e=>e.code==='OTP_EXPIRED');
 // A mail that could not be sent never leaves an open challenge.
 f.auth.mail=sendOtpEmail;f.config.mailHost='127.0.0.1';f.config.mailPort='1';
 await assert.rejects(f.auth.startEmailOtp({email:'unsent@example.invalid'},'test'),e=>e.code==='EMAIL_NOT_SENT'&&e.status===503);
 assert.equal((await f.store.get('SELECT COUNT(*) AS open FROM auth_challenges WHERE consumed=0 AND expires_at>?',[f.clock()])).open,0);
 assert.equal(await f.store.get("SELECT id FROM users WHERE subject LIKE 'email:%'"),undefined);
});
test('the store review address signs in with its fixed code, gets no mail, is never an admin and reaches paid features without buying',async t=>{
 const f=await fixture(t),sent=emailSignIn(f),address='store-review@example.invalid',fixed='482915';
 const verify=(challenge,code,email=address)=>f.auth.verifyEmailOtp({challengeId:challenge.challengeId,email,code});
 const nextWindow=()=>f.advance(15*60000+1);
 // Half a setting, a code that is not six digits or an admin address never switches it on: the address is then like any other.
 for(const settings of [{reviewEmail:address},{reviewCode:fixed},{reviewEmail:address,reviewCode:'48291'},{reviewEmail:address,reviewCode:fixed,admins:new Set([`email:${address}`])}]){
  const config={...f.config,reviewEmail:undefined,reviewCode:undefined,...settings};assert.equal(reviewSignIn(config,address),false);
 }
 assert.equal(reviewSignIn({...f.config,reviewEmail:address,reviewCode:fixed},'someone@example.invalid'),false);
 const ordinary=await f.auth.startEmailOtp({email:address},'test');assert.equal(sent.length,1);
 if(sent[0].code!==fixed)await assert.rejects(verify(ordinary,fixed),e=>e.code==='OTP_INVALID');
 // Switched on: no mail goes out, the answer looks the same and only the fixed code opens the account.
 Object.assign(f.config,{reviewEmail:address,reviewCode:fixed});nextWindow();
 const first=await f.auth.startEmailOtp({email:' Store-Review@Example.invalid '},'test');
 assert.deepEqual(Object.keys(first).sort(),['challengeId','expiresAt','resendAfterSeconds']);assert.equal(sent.length,1);
 assert.ok(!(await f.store.get('SELECT code_hash FROM auth_challenges WHERE id=?',[first.challengeId])).code_hash.includes(fixed));
 await assert.rejects(verify(first,'000000'),e=>e.code==='OTP_INVALID');
 const session=await verify(first,fixed);
 const user=await f.store.get('SELECT subject,email,phone,role FROM users WHERE id=?',[session.userId]);
 assert.deepEqual({...user},{subject:`email:${address}`,email:address,phone:null,role:'user'});
 // Reviewers cannot buy anything: with its passport the account gets Plus and a token balance of its own, once.
 const balance=async id=>Number((await f.store.get('SELECT COALESCE(SUM(amount),0) AS total FROM wallet_entries WHERE user_id=?',[id])).total);
 const reviewer=await f.auth.actor(session.accessToken);
 const saved=await f.cmd(reviewer,'profile.save',f.passport('Store review'));assert.equal(saved.snapshot.subscription?.status,'active');
 await f.cmd(reviewer,'profile.save',{...f.passport('Store review'),expectedVersion:1});
 assert.equal(await balance(reviewer.id),f.config.welcomeTokens+1000);
 const plus=await f.store.get('SELECT product_id,status,expires_at FROM subscriptions WHERE user_id=?',[reviewer.id]);
 assert.equal(plus.status,'active');assert.ok(Number(plus.expires_at)>f.clock()+365*86400000);
 // The same code works again with a new challenge, and five wrong guesses still close a challenge.
 const again=await f.auth.startEmailOtp({email:address},'test');assert.equal((await verify(again,fixed)).userId,session.userId);
 await assert.rejects(verify(again,fixed),e=>e.code==='OTP_EXPIRED');
 nextWindow();const guessed=await f.auth.startEmailOtp({email:address},'test');
 for(let i=0;i<5;i++)await assert.rejects(verify(guessed,'111111'),e=>e.code==='OTP_INVALID');
 await assert.rejects(verify(guessed,fixed),e=>e.code==='OTP_EXPIRED');
 // Every other address still gets its own random code by mail; the fixed code is worth nothing there.
 const player=await f.auth.startEmailOtp({email:'player@example.invalid'},'test');assert.equal(sent.length,2);assert.equal(sent[1].to,'player@example.invalid');
 if(sent[1].code!==fixed)await assert.rejects(verify(player,fixed,'player@example.invalid'),e=>e.code==='OTP_INVALID');
 const ordinaryPlayer=await f.auth.actor((await verify(player,sent[1].code,'player@example.invalid')).accessToken);
 await f.cmd(ordinaryPlayer,'profile.save',f.passport('Sporcu'));
 assert.equal(await balance(ordinaryPlayer.id),f.config.welcomeTokens);assert.equal(await f.store.get('SELECT user_id FROM subscriptions WHERE user_id=?',[ordinaryPlayer.id]),undefined);
 // A fixed code must not be guessable at leisure: the address gets twenty codes a day, whatever the shorter limits allow.
 for(let asked=3;asked<20;asked++){nextWindow();await f.auth.startEmailOtp({email:address},'test');}
 nextWindow();await assert.rejects(f.auth.startEmailOtp({email:address},'test'),e=>e.code==='RATE_LIMITED'&&e.status===429);
 f.advance(24*3600000);assert.ok((await f.auth.startEmailOtp({email:address},'test')).challengeId);assert.equal(sent.length,2);
});
test('the sign-in code mail is addressed from Matchora and carries only the code',async()=>{
 const config={mailHost:'smtp.example.invalid',mailUser:'sender@example.invalid',mailPassword:'test-only-password',mailFrom:'sender@example.invalid',mailFromName:'Matcho"ra\r\n<x>'};
 assert.equal(mailConfigured(config),true);
 for(const missing of ['mailHost','mailUser','mailPassword','mailFrom'])assert.equal(mailConfigured({...config,[missing]:''}),false);
 assert.equal(mailConfigured({...config,mailFrom:'not an address'}),false);
 const mail=otpEmail(config,'player@example.invalid','482913',10);
 assert.deepEqual(mail.from,{name:'Matchorax',address:'sender@example.invalid'});assert.equal(mail.to,'player@example.invalid');
 assert.ok(mail.text.includes('482913')&&mail.html.includes('482913')&&mail.text.includes('10 dakika')&&mail.text.includes('10 minutes'));
 assert.ok(!mail.subject.includes('482913')&&!/https?:\/\//.test(mail.text+mail.html));
 // The mail library builds a valid message from it without opening a connection.
 const {default:nodemailer}=await import('nodemailer');
 const built=JSON.parse((await nodemailer.createTransport({jsonTransport:true}).sendMail(mail)).message);
 assert.equal(built.to[0].address,'player@example.invalid');assert.equal(built.from.name,'Matchorax');assert.equal(built.subject,mail.subject);
});
test('private Supabase storage authenticates every operation and never exposes a public object URL',async()=>{
 const requests=[],bytes=Buffer.from([255,216,1,2]);
 const storage=new SupabaseMediaStore('https://project.supabase.co','server-secret','matchora-private',async(url,options)=>{requests.push({url,options});return options.method==='POST'||options.method==='DELETE'?Response.json({}):new Response(bytes);});
 const key='12345678-1234-1234-1234-123456789012';await storage.put(key,bytes);assert.deepEqual(await storage.get(key),bytes);await storage.remove(key);
 assert.ok(requests.every(r=>r.options.headers.Authorization==='Bearer server-secret'&&!r.url.includes('/public/')));
 assert.equal(requests[0].options.headers['x-upsert'],'false');assert.equal(requests[1].url,`https://project.supabase.co/storage/v1/object/authenticated/matchora-private/${key}`);
 assert.deepEqual(JSON.parse(requests[2].options.body),{prefixes:[key]});await assert.rejects(storage.get('../private'));
});
test('image uploads are decoded and re-encoded; unreferenced media cleanup retries storage failures',async t=>{
 const f=await fixture(t),image=await sharp({create:{width:8,height:8,channels:3,background:'red'}}).png().toBuffer();
 const upload=await f.service.upload(f.host,image,'image/png');assert.equal(upload.mime,'image/jpeg');
 const data=await f.service.mediaFile(f.host,upload.id);assert.equal((await sharp(data.bytes).metadata()).format,'jpeg');
 f.advance(86400001);const remove=f.service.media.remove.bind(f.service.media);f.service.media.remove=async()=>{throw new Error('offline');};await cleanMedia(f.service);
 assert.equal((await f.store.get('SELECT status FROM uploads WHERE id=?',[upload.id])).status,'deleted');assert.equal((await f.store.get('SELECT attempts FROM storage_deletions')).attempts,1);
 f.service.media.remove=remove;f.advance(61000);await cleanMedia(f.service);assert.equal(await f.store.get('SELECT * FROM storage_deletions'),undefined);
});
test('direct Twilio SMS uses server credentials and sending failures consume the challenge',async t=>{
 let request;const config={twilioAccountSid:'AC'+'a'.repeat(32),twilioAuthToken:'private',twilioFrom:'+15005550006'};
 await sendOtpSms(config,'+905321234567','123456','id',async(url,options)=>{request={url,options};return Response.json({sid:'SM'});});
 assert.equal(request.options.body.get('To'),'+905321234567');assert.ok(request.options.body.get('Body').includes('123456'));assert.ok(request.options.headers.Authorization.startsWith('Basic '));
 const f=await fixture(t);Object.assign(f.config,config);f.auth.request=async()=>new Response('',{status:503});
 await assert.rejects(f.auth.startOtp({phone:'5321234567'},'test'),e=>e.code==='SMS_UNAVAILABLE');assert.equal((await f.store.get('SELECT consumed FROM auth_challenges')).consumed,1);
});
test('message pagination keeps a stable order for equal timestamps and respects ownership',async t=>{
 const f=await fixture(t);await f.cmd(f.guest,'preferences.save',{privacy:{dmPolicy:'Herkes'}});const thread=(await f.cmd(f.host,'chat.direct',{userId:f.guest.id})).result.id;
 for(let n=0;n<7;n++)await f.cmd(f.host,'chat.send',{threadId:thread,text:`Mesaj ${n}`});
 const ids=[];let before;do{const page=await f.service.messages(f.guest,thread,before,3);assert.ok(page.items.every(m=>m.senderName==='Ev sahibi'&&!m.isMine&&m.createdAt===f.clock()));ids.push(...page.items.map(m=>m.id));before=page.nextCursor;}while(before);
 assert.equal(ids.length,7);assert.equal(new Set(ids).size,7);await assert.rejects(f.service.messages(f.other,thread),e=>e.code==='FORBIDDEN');
});


test('publishing a memory and sharing its photo is atomic and idempotent',async t=>{
 const f=await fixture(t);await f.cmd(f.guest,'preferences.save',{privacy:{dmPolicy:'Herkes'}});
 const threadId=(await f.cmd(f.host,'chat.direct',{userId:f.guest.id})).result.id;
 const image=await sharp({create:{width:8,height:8,channels:3,background:'blue'}}).jpeg().toBuffer();
 const upload=await f.service.upload(f.host,image,'image/jpeg');
 const payload={caption:'Saha anısı',sport:'FOOTBALL',venue:'Kadıköy saha',city:'İstanbul',area:'Kadıköy',uploadId:upload.id,shareThreadId:threadId};
 const first=await f.cmd(f.host,'memory.create',payload,'memory-and-chat-1');
 const repeat=await f.cmd(f.host,'memory.create',payload,'memory-and-chat-1');
 assert.equal(repeat.result.id,first.result.id);assert.equal(repeat.result.messageId,first.result.messageId);
 assert.equal((await f.store.get('SELECT COUNT(*) AS n FROM memories')).n,1);
 const messages=await f.service.messages(f.guest,threadId);assert.equal(messages.items.length,1);assert.equal(messages.items[0].uploadId,upload.id);
 const feed=(await f.service.bootstrap(f.guest)).memories;assert.equal(feed.length,1);assert.equal(feed[0].id,first.result.id);assert.equal(feed[0].status,'approved');
 await f.cmd(f.host,'memory.create',{...payload,shareThreadId:null},'memory-feed-only-1');
 assert.equal((await f.store.get('SELECT COUNT(*) AS n FROM memories')).n,2);
 assert.equal((await f.service.messages(f.guest,threadId)).items.length,1);
});
test('memory plus chat rejects foreign threads and disabled chat without publishing partial data',async t=>{
 const f=await fixture(t);await f.cmd(f.guest,'preferences.save',{privacy:{dmPolicy:'Herkes'}});
 const threadId=(await f.cmd(f.host,'chat.direct',{userId:f.guest.id})).result.id;
 const image=await sharp({create:{width:8,height:8,channels:3,background:'blue'}}).jpeg().toBuffer();
 const upload=await f.service.upload(f.other,image,'image/jpeg');
 const payload={caption:'Özel fotoğraf',sport:'FOOTBALL',venue:'Saha',city:'İstanbul',area:'Kadıköy',uploadId:upload.id,shareThreadId:threadId};
 await assert.rejects(f.cmd(f.other,'memory.create',payload),e=>e.code==='FORBIDDEN');
 assert.equal((await f.store.get('SELECT COUNT(*) AS n FROM memories')).n,0);
 await f.cmd(f.admin,'admin.feature.set',{name:'chat',enabled:false});
 await assert.rejects(f.cmd(f.other,'memory.create',payload),e=>e.code==='FEATURE_UNAVAILABLE');
 assert.equal((await f.store.get('SELECT COUNT(*) AS n FROM memories')).n,0);
 assert.equal((await f.store.get('SELECT COUNT(*) AS n FROM messages')).n,0);
});

test('an address listed as admin gets the admin role at its next e-mail sign-in, even when its account already exists',async t=>{
 const f=await fixture(t),sent=emailSignIn(f),address='owner@example.invalid';
 const signIn=async email=>{const challenge=await f.auth.startEmailOtp({email},'test');return f.auth.verifyEmailOtp({challengeId:challenge.challengeId,email,code:sent.at(-1).code});};
 const role=async session=>(await f.auth.actor(session.accessToken)).role;
 // The account is created as an ordinary one, before the address is listed.
 const before=await signIn(address);assert.equal(await role(before),'user');
 f.config.admins=new Set([`email:${address}`]);
 const after=await signIn(address);
 assert.equal(after.userId,before.userId);assert.equal(await role(after),'admin');
 // Every other address stays ordinary, and so does a social sign-in that only shares the address.
 assert.equal(await role(await signIn('player@example.invalid')),'user');
 f.config.userInfoUrl='https://auth.example.invalid/user';
 f.auth.request=async()=>Response.json({id:'social-user-0001',email:address,email_confirmed_at:'2026-11-03T09:00:00Z'});
 assert.equal(await role(await f.auth.exchange({providerToken:'synthetic-provider-token-0001'})),'user');
});
