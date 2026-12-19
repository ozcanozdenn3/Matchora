const dayFormat = new Intl.DateTimeFormat('tr-TR',{timeZone:'Europe/Istanbul',day:'numeric',month:'short'});
const timeFormat = new Intl.DateTimeFormat('tr-TR',{timeZone:'Europe/Istanbul',hour:'2-digit',minute:'2-digit',hour12:false});
const messageDayFormat = new Intl.DateTimeFormat('tr-TR',{timeZone:'Europe/Istanbul',year:'numeric',day:'numeric',month:'short'});
import { publicMemoryPayload } from './memory-feed.mjs';
import { meetingLocation } from './event-locations.mjs';
import { catalogPage, catalogItem } from './catalog.mjs';
import { notificationPage } from './notification-feed.mjs';
import { rankingRows } from './rankings.mjs';
import { chatMemberState,chatMessageRows,chatUnread,messageContent } from './chat-state.mjs';
import { eventCursor, readEventCursor } from './event-cursor.mjs';
import { ratingStatus } from './rating.mjs';
import { legalConfiguration } from './legal.mjs';
import { progression } from './progression.mjs';
import { tournamentDetails } from './tournament-details.mjs';
import { teamStatistics } from './team-matches.mjs';
import { ensure, json, text } from './errors.mjs';
import { matchScore } from './matchmaking.mjs';
import { eventNetworkMembership } from './event-network.mjs';
import { canonicalTurkishCity, sameTurkishPlace } from './turkish-locale.mjs';
import { sealCursor, openCursor } from './opaque-cursor.mjs';
import { assertThread, profile, wallet, row, eventInviteCode } from './model.mjs';
import { creationFee } from './fees.mjs';
export const dateLabel = stamp => dayFormat.format(Number(stamp));
export const timeLabel = stamp => timeFormat.format(Number(stamp));
function projectPublicPlayer(userId, row) {
 if (!row || row.status !== 'active') return {id:userId,name:'Silinen sporcu',skills:[],area:'',reliability:0,verifiedMatches:0,verifications:[]};
 if (!row.profile_payload) return {id:userId,name:'Yeni sporcu',skills:[],area:'',reliability:0,verifiedMatches:0,verifications:[]};
 const data=json(row.profile_payload),privacy=row.prefs_privacy?json(row.prefs_privacy):{};
 return {id:userId,name:data.name,city:data.city,area:data.area,bio:data.bio??'',dominantSide:data.dominantSide??'',availability:data.availability??[],campus:data.campus??null,company:data.company??null,jerseyNumber:data.jerseyNumber??null,skills:data.skills,...(data.customSportNames?.length?{customSportNames:data.customSportNames}:{}),verifications:data.verifications,verifiedMatches:data.verifiedMatches,reliability:privacy.showReliability===false?0:data.reliability,reliabilityVisible:privacy.showReliability!==false,fairPlay:data.fairPlay,avatarUploadId:data.avatarUploadId};
}
export async function preloadPublicPlayers(ctx,userIds) {
 ctx.publicPlayers??=new Map();
 const missing=[...new Set(userIds.filter(Boolean))].filter(id=>!ctx.publicPlayers.has(id));
 if(!missing.length)return;
 for(let i=0;i<missing.length;i+=200){
  const chunk=missing.slice(i,i+200),q=chunk.map(()=>'?').join(',');
  const rows=await ctx.db.all(`SELECT u.id, u.status, p.payload AS profile_payload, pr.privacy AS prefs_privacy FROM users u LEFT JOIN profiles p ON p.user_id=u.id LEFT JOIN preferences pr ON pr.user_id=u.id WHERE u.id IN (${q})`,chunk);
  const byId=new Map(rows.map(r=>[r.id,r]));
  for(const uid of chunk)ctx.publicPlayers.set(uid,projectPublicPlayer(uid,byId.get(uid)));
 }
}
export async function publicPlayer(ctx,userId) {
 ctx.publicPlayers??=new Map();if(ctx.publicPlayers.has(userId))return ctx.publicPlayers.get(userId);
 const row = await ctx.db.get("SELECT u.id, u.status, p.payload AS profile_payload, pr.privacy AS prefs_privacy FROM users u LEFT JOIN profiles p ON p.user_id=u.id LEFT JOIN preferences pr ON pr.user_id=u.id WHERE u.id=?", [userId]);
 const result=projectPublicPlayer(userId,row);ctx.publicPlayers.set(userId,result);return result;
}
export async function preloadEvents(ctx,eventRows) {
 ctx.eventMembersByEventId??=new Map();
 ctx.waitlistCountByEventId??=new Map();
 ctx.eventLocationsByEventId??=new Map();
 const ids=[...new Set(eventRows.map(e=>e.id).filter(Boolean))].filter(id=>!ctx.eventMembersByEventId.has(id));
 if(!ids.length)return;
 for(const eid of ids){
  ctx.eventMembersByEventId.set(eid,[]);
  ctx.waitlistCountByEventId.set(eid,0);
  ctx.eventLocationsByEventId.set(eid,null);
 }
 for(let i=0;i<ids.length;i+=200){
  const chunk=ids.slice(i,i+200),q=chunk.map(()=>'?').join(',');
  for(const m of await ctx.db.all(`SELECT event_id,user_id,side,checked_in_at FROM event_members WHERE event_id IN (${q}) AND status='joined' ORDER BY joined_at,user_id`,chunk)){
   ctx.eventMembersByEventId.get(m.event_id).push(m);
  }
  for(const w of await ctx.db.all(`SELECT event_id,COUNT(*) AS n FROM waitlist WHERE event_id IN (${q}) AND status IN ('waiting','offered') GROUP BY event_id`,chunk)){
   ctx.waitlistCountByEventId.set(w.event_id,Number(w.n));
  }
  if(ctx.actor){
   for(const loc of await ctx.db.all(`SELECT event_id,latitude,longitude FROM event_locations WHERE event_id IN (${q})`,chunk)){
    ctx.eventLocationsByEventId.set(loc.event_id,{latitude:Number(loc.latitude),longitude:Number(loc.longitude)});
   }
  }
 }
}
export async function eventView(ctx,event){
 const own=ctx.actor?(ctx.ownProfileRow??await ctx.db.get('SELECT payload FROM profiles WHERE user_id=?',[ctx.actor.id])):null;
 const score=await matchScore(ctx,event,own?json(own.payload):null);
 const data=json(event.payload);
 const members=ctx.eventMembersByEventId?.has(event.id)?ctx.eventMembersByEventId.get(event.id):await ctx.db.all("SELECT user_id,side,checked_in_at FROM event_members WHERE event_id=? AND status='joined' ORDER BY joined_at,user_id",[event.id]);
 const waitlistCount=ctx.waitlistCountByEventId?.has(event.id)?ctx.waitlistCountByEventId.get(event.id):Number((await ctx.db.get("SELECT COUNT(*) AS n FROM waitlist WHERE event_id=? AND status IN ('waiting','offered')",[event.id])).n);
 // Seats currently offered to someone else on the waitlist: free on paper, but not joinable by this viewer.
 const reservedSeats=waitlistCount>0?Number((await ctx.db.get("SELECT COUNT(*) AS n FROM waitlist WHERE event_id=? AND status='offered' AND offered_until>? AND user_id<>?",[event.id,ctx.now,ctx.actor?.id??''])).n):0;
 return{...data,reservedSeats,...(ctx.actor?.id===event.host_id?{inviteCode:eventInviteCode(ctx,event.id)}:{}),meetingLocation:await meetingLocation(ctx,event),score,id:event.id,hostId:event.host_id,status:event.status,capacity:event.capacity,startsAtEpochMillis:Number(event.starts_at),startsInMin:Math.round((Number(event.starts_at)-ctx.now)/60000),durationMin:Math.round((Number(event.ends_at)-Number(event.starts_at))/60000),day:dateLabel(event.starts_at),time:timeLabel(event.starts_at),participantIds:members.map(m=>m.user_id),checkedInParticipantIds:members.filter(m=>m.checked_in_at).map(m=>m.user_id),homeParticipantIds:members.filter(m=>m.side==='home').map(m=>m.user_id),awayParticipantIds:members.filter(m=>m.side==='away').map(m=>m.user_id),waitlistCount,commitmentTokens:event.commitment,version:event.version,approximateLocation:event.latitude==null?null:{latitude:Math.round(event.latitude*100)/100,longitude:Math.round(event.longitude*100)/100}};
}
export async function canSeeEvent(ctx,event){const p=json(event.payload);if(!['CAMPUS','COMPANY'].includes(p.networkScope))return true;return !!await eventNetworkMembership(ctx,p);}
async function threadView(ctx,t) {
 const memberState=await chatMemberState(ctx,t.id);if(memberState.hidden)return null;
 const revision=await ctx.db.get('SELECT revision FROM thread_revisions WHERE thread_id=?',[t.id]);
 let blocked=false;try{await assertThread(ctx,t.id);}catch{blocked=true;}
 const members=await ctx.db.all('SELECT user_id FROM thread_members WHERE thread_id=?',[t.id]);
 const messages=blocked?[]:(await chatMessageRows(ctx,t.id,{memberState})).reverse(),unread=blocked?0:await chatUnread(ctx,t.id,memberState);
 await preloadPublicPlayers(ctx,[...members.map(m=>m.user_id),...messages.map(m=>m.sender_id)]);
 const uploadIds=[...new Set(messages.map(m=>m.upload_id).filter(Boolean))];
 if(uploadIds.length){
  ctx.memoryMetaByUploadId??=new Map();
  const missingUploads=uploadIds.filter(uid=>!ctx.memoryMetaByUploadId.has(uid));
  for(const uid of missingUploads)ctx.memoryMetaByUploadId.set(uid,null);
  for(let i=0;i<missingUploads.length;i+=200){
   const chunk=missingUploads.slice(i,i+200),q=chunk.map(()=>'?').join(',');
   for(const mem of await ctx.db.all(`SELECT id,upload_id,status,payload,created_at FROM memories WHERE upload_id IN (${q}) AND status<>'deleted' ORDER BY created_at DESC`,chunk)){
    if(ctx.memoryMetaByUploadId.get(mem.upload_id)===null)ctx.memoryMetaByUploadId.set(mem.upload_id,mem);
   }
  }
 }
 let title=t.title;
 if(t.kind==='DIRECT'){const other=members.find(m=>m.user_id!==ctx.actor.id);title=other?(await publicPlayer(ctx,other.user_id)).name:title;}
 return{id:t.id,type:t.kind,title,memberIds:members.map(m=>m.user_id),memberCount:members.length,relatedEventId:t.event_id,relatedTeamId:t.team_id,activityAt:Number(t.activity_at??t.created_at),historyRevision:`${Number(revision?.revision??0)}:${memberState.version}`,nextMessageCursor:messages.length===100?Buffer.from(JSON.stringify([Number(messages[0].created_at),messages[0].id,Number(messages[0].sequence)])).toString('base64url'):null,messages:await Promise.all(messages.map(m=>messageView(ctx,m))),unread,muted:!!t.muted,locked:blocked};
}
async function unreadThreadCount(ctx) {
 const candidates=await ctx.db.all(`SELECT t.id FROM threads t JOIN thread_members tm ON tm.thread_id=t.id
 LEFT JOIN thread_member_state s ON s.thread_id=t.id AND s.user_id=tm.user_id
 WHERE tm.user_id=? AND COALESCE(s.hidden,0)=0 AND EXISTS(
 SELECT 1 FROM messages m LEFT JOIN message_metadata x ON x.message_id=m.id WHERE m.thread_id=t.id AND m.sender_id<>?
 AND x.deleted_at IS NULL AND ((x.sequence IS NULL AND m.created_at>tm.read_at) OR
 (x.sequence>COALESCE(s.read_sequence,0) AND x.sequence>COALESCE(s.clear_sequence,0)))
 AND NOT EXISTS(SELECT 1 FROM message_hides h WHERE h.message_id=m.id AND h.user_id=?))`,[ctx.actor.id,ctx.actor.id,ctx.actor.id]);
 let count=0;for(const thread of candidates){try{await assertThread(ctx,thread.id);}catch{continue;}if(await chatUnread(ctx,thread.id)>0)count++;}
 return count;
}
const inboxThreadSelect = `SELECT t.*,m.muted,CASE WHEN COALESCE(s.updated_at,0)>COALESCE((SELECT MAX(created_at) FROM messages z WHERE z.thread_id=t.id),t.created_at) THEN s.updated_at ELSE COALESCE((SELECT MAX(created_at) FROM messages z WHERE z.thread_id=t.id),t.created_at) END AS activity_at FROM threads t JOIN thread_members m ON m.thread_id=t.id LEFT JOIN thread_member_state s ON s.thread_id=t.id AND s.user_id=m.user_id`;
export async function chatInbox(ctx,filters={}) {
 ensure(ctx.actor,401,'UNAUTHENTICATED','Giriş yapmalısın.');
 const size=Math.min(100,Math.max(1,Number(filters.limit)||100)),cursor=filters.after?openCursor(ctx,'chat-inbox',filters.after):null;
 if(cursor)ensure(Array.isArray(cursor)&&cursor.length===2&&Number.isSafeInteger(cursor[0])&&typeof cursor[1]==='string',400,'INVALID_CURSOR','Sohbet sayfası geçersiz.');
 let sql=`SELECT * FROM (${inboxThreadSelect} WHERE m.user_id=? AND COALESCE(s.hidden,0)=0) inbox`;
 const params=[ctx.actor.id];if(cursor){sql+=' WHERE (activity_at<? OR (activity_at=? AND id<?))';params.push(cursor[0],cursor[0],cursor[1]);}
 sql+=' ORDER BY activity_at DESC,id DESC LIMIT ?';params.push(size+1);
 const rows=await ctx.db.all(sql,params),items=[];for(const t of rows.slice(0,size)){const view=await threadView(ctx,t);if(view)items.push(view);}
 const last=rows[size-1],ids=[...new Set(items.flatMap(t=>t.memberIds))];
 await preloadPublicPlayers(ctx,ids);
 return{items,players:await Promise.all(ids.map(id=>publicPlayer(ctx,id))),unreadThreadCount:await unreadThreadCount(ctx),nextCursor:rows.length>size?sealCursor(ctx,'chat-inbox',[Number(last.activity_at),last.id]):null};
}
export async function chatDetail(ctx,threadId) {
 ensure(ctx.actor,401,'UNAUTHENTICATED','Giriş yapmalısın.');
 const t=await ctx.db.get(`${inboxThreadSelect} WHERE t.id=? AND m.user_id=?`,[threadId,ctx.actor.id]);
 ensure(t,404,'NOT_FOUND','Sohbet bulunamadı.');const item=await threadView(ctx,t);ensure(item,404,'NOT_FOUND','Sohbet bulunamadı.');
 await preloadPublicPlayers(ctx,item.memberIds);
 const notifications=await ctx.db.get("SELECT COUNT(*) AS n FROM notifications n WHERE n.user_id=? AND n.read_at IS NULL AND NOT EXISTS(SELECT 1 FROM notification_hides h WHERE h.notification_id=n.id AND h.user_id=n.user_id)",[ctx.actor.id]);
 return{item,players:await Promise.all(item.memberIds.map(id=>publicPlayer(ctx,id))),unreadThreadCount:await unreadThreadCount(ctx),unreadNotificationCount:Number(notifications.n)};
}
export async function eventList(ctx,filters={}){
 const size=Math.min(200,Math.max(1,Number(filters.limit)||100));
 const cursor=filters.after?readEventCursor(ctx,filters.after):null;
 let sql="SELECT * FROM events WHERE status IN ('PUBLISHED','FILLING','FULL','IN_PROGRESS') AND ends_at>?",params=[ctx.now];
 if(cursor){sql+=' AND (starts_at>? OR (starts_at=? AND id>?))';params.push(cursor[0],cursor[0],cursor[1]);}
 const city=filters.city??ctx.discoveryCity;
 if(city){sql+=' AND city=?';params.push(canonicalTurkishCity(text(city,'İl',2,60)));}
 if(filters.sport){sql+=' AND sport=?';params.push(filters.sport);}
 // A map asks for what lies in the area it shows, whatever the city. The public (rounded) point is what is compared.
 const area=['south','west','north','east'].map(key=>filters[key]);
 if(area.some(value=>value!=null)){
  const [south,west,north,east]=area.map(value=>value==null||value===''?NaN:Number(value));
  ensure([south,west,north,east].every(Number.isFinite)&&south>=-90&&north<=90&&south<=north&&west>=-180&&east<=180&&west<=east,400,'INVALID_AREA','Harita alanı geçersiz.');
  sql+=' AND latitude BETWEEN ? AND ? AND longitude BETWEEN ? AND ?';params.push(south,north,west,east);
 }
 sql+=' ORDER BY starts_at,id LIMIT ?';params.push(size+1);
 if(ctx.actor&&ctx.ownProfileRow===undefined)ctx.ownProfileRow=await ctx.db.get('SELECT * FROM profiles WHERE user_id=?',[ctx.actor.id]);
 if(ctx.actor&&ctx.matchSignalsEnabled===undefined){const prefs=await ctx.db.get('SELECT privacy FROM preferences WHERE user_id=?',[ctx.actor.id]);ctx.matchSignalsEnabled=!prefs||json(prefs.privacy).chemistrySignals!==false;}
 const rows=await ctx.db.all(sql,params),visible=[];
 for(const event of rows.slice(0,size))if(await canSeeEvent(ctx,event))visible.push(event);
 if(visible.length)await preloadEvents(ctx,visible);
 const items=[];for(const event of visible)items.push(await eventView(ctx,event));
 return{items,nextCursor:rows.length>size?eventCursor(ctx,rows[size-1]):null};
}
async function mergeOwnCatalog(ctx,kind,publicItems,records){
 const merged=new Map(publicItems.map(item=>[item.id,item]));
 for(const record of records)if(!merged.has(record.id)){const item=await catalogItem(ctx,kind,record);if(item)merged.set(item.id,item);}
 return [...merged.values()];
}
async function recentMemories(ctx) {
 ctx.publicPlayers ??= new Map();
 const memories=[];const blockedMemoryActors=ctx.actor?new Set((await ctx.db.all('SELECT target_id AS id FROM blocks WHERE user_id=? UNION SELECT user_id AS id FROM blocks WHERE target_id=?',[ctx.actor.id,ctx.actor.id])).map(r=>r.id)):null;
 const memoryRows=await ctx.db.all("SELECT * FROM memories WHERE status='approved' OR (author_id=? AND status IN ('pending','rejected')) ORDER BY created_at DESC LIMIT 50",[ctx.actor?.id??'']);
 const visibleMemoryRows=memoryRows.filter(m=>!blockedMemoryActors?.has(m.author_id));
 const memoryLikeCounts=new Map(),likedMemories=new Set(),rejectedReasons=new Map();
 if(visibleMemoryRows.length){
  await preloadPublicPlayers(ctx,visibleMemoryRows.map(m=>m.author_id));
  const mIds=visibleMemoryRows.map(m=>m.id),mq=mIds.map(()=>'?').join(',');
  for(const c of await ctx.db.all(`SELECT memory_id,COUNT(*) AS n FROM memory_likes WHERE memory_id IN (${mq}) GROUP BY memory_id`,mIds))memoryLikeCounts.set(c.memory_id,Number(c.n));
  if(ctx.actor){
   for(const l of await ctx.db.all(`SELECT memory_id FROM memory_likes WHERE user_id=? AND memory_id IN (${mq})`,[ctx.actor.id,...mIds]))likedMemories.add(l.memory_id);
   const ownRejected=visibleMemoryRows.filter(m=>m.author_id===ctx.actor.id&&m.status==='rejected').map(m=>m.id);
   if(ownRejected.length){const rq=ownRejected.map(()=>'?').join(',');for(const a of await ctx.db.all(`SELECT target_id,metadata FROM audit_log WHERE action='admin.memory.review' AND target_id IN (${rq}) ORDER BY created_at DESC,id DESC`,ownRejected))if(!rejectedReasons.has(a.target_id))rejectedReasons.set(a.target_id,json(a.metadata).reason??null);}
  }
 }
 for(const m of visibleMemoryRows){const author=ctx.publicPlayers.get(m.author_id)??await publicPlayer(ctx,m.author_id);const reason=rejectedReasons.get(m.id);memories.push({...publicMemoryPayload(m.payload,blockedMemoryActors),id:m.id,authorId:m.author_id,authorName:author.name,authorAvatarUploadId:author.avatarUploadId??null,uploadId:m.upload_id,status:m.status,likes:memoryLikeCounts.get(m.id)??0,likedByMe:likedMemories.has(m.id),createdAt:Number(m.created_at),...(reason?{moderationReason:reason}:{})});}
 return memories;
}

export async function snapshot(ctx){
 ctx.publicPlayers=new Map();ctx.ownProfileRow=ctx.actor?await ctx.db.get('SELECT * FROM profiles WHERE user_id=?',[ctx.actor.id]):null;
 const prefs=ctx.actor?await row(ctx,'preferences','user_id',ctx.actor.id):null;
 if(prefs)ctx.matchSignalsEnabled=json(prefs.privacy).chemistrySignals!==false;
 const savedDiscovery=ctx.actor?await ctx.db.get('SELECT payload FROM discovery_preferences WHERE user_id=?',[ctx.actor.id]):null;
 if(ctx.actor)ctx.ownDiscovery=savedDiscovery?json(savedDiscovery.payload):{};
 const rawBrowseCity=ctx.discoveryCity??(savedDiscovery?ctx.ownDiscovery.city:ctx.ownProfileRow?json(ctx.ownProfileRow.payload).city:null);
 const browseCity=rawBrowseCity?canonicalTurkishCity(rawBrowseCity):null;
 const publicRows=await ctx.db.all("SELECT * FROM events WHERE status IN ('PUBLISHED','FILLING','FULL','IN_PROGRESS') AND ends_at>?"+(browseCity?' AND city=?':'')+" ORDER BY starts_at,id LIMIT 201",browseCity?[ctx.now,browseCity]:[ctx.now]);
 const publicEvents=publicRows.slice(0,200),nextEventCursor=publicRows.length>200?eventCursor(ctx,publicEvents[199]):null;
 const ownEvents=ctx.actor?await ctx.db.all("SELECT DISTINCT e.* FROM events e LEFT JOIN event_members m ON m.event_id=e.id AND m.user_id=? WHERE e.status NOT IN ('DRAFT','ARCHIVED') AND (e.host_id=? OR (m.user_id=? AND m.status='joined')) ORDER BY e.starts_at DESC LIMIT 100",[ctx.actor.id,ctx.actor.id,ctx.actor.id]):[];
 const activeOwnEvents=ctx.actor?await ctx.db.all("SELECT DISTINCT e.* FROM events e WHERE e.status IN ('PUBLISHED','FILLING','FULL','IN_PROGRESS') AND e.ends_at>? AND (e.host_id=? OR e.id IN (SELECT event_id FROM event_members WHERE user_id=? AND status='joined') OR e.id IN (SELECT scope_id FROM join_requests WHERE scope='event' AND user_id=? AND status='pending') OR e.id IN (SELECT event_id FROM waitlist WHERE user_id=? AND status IN ('waiting','offered')))",[ctx.now,ctx.actor.id,ctx.actor.id,ctx.actor.id,ctx.actor.id]):[];
 const eventRows=[...new Map([...publicEvents,...ownEvents,...activeOwnEvents].map(e=>[e.id,e])).values()].sort((a,b)=>Number(a.starts_at)-Number(b.starts_at));
 const visibleEventRows=[];for(const e of eventRows)if(await canSeeEvent(ctx,e))visibleEventRows.push(e);
 if(visibleEventRows.length)await preloadEvents(ctx,visibleEventRows);
 const events=[];for(const e of visibleEventRows)events.push(await eventView(ctx,e));
 const users=await ctx.db.all("SELECT user_id FROM profiles JOIN users ON users.id=profiles.user_id WHERE users.status='active' AND users.subject NOT LIKE 'system:%' ORDER BY updated_at DESC LIMIT 200");
 await preloadPublicPlayers(ctx,users.map(u=>u.user_id));
 const players=[];for(const u of users)players.push(ctx.publicPlayers.get(u.user_id));
 const publicTeamPage=await catalogPage(ctx,'teams',{limit:100}),ownTeams=ctx.actor?await ctx.db.all("SELECT DISTINCT t.* FROM teams t LEFT JOIN team_members m ON m.team_id=t.id AND m.user_id=? WHERE t.captain_id=? OR m.status='joined' OR t.id IN (SELECT team_id FROM team_invites WHERE user_id=? AND status='pending') OR t.id IN (SELECT scope_id FROM join_requests WHERE scope='team' AND user_id=? AND status='pending')",[ctx.actor.id,ctx.actor.id,ctx.actor.id,ctx.actor.id]):[];
 const teams=await mergeOwnCatalog(ctx,'teams',publicTeamPage.items,ownTeams);
 const publicTournamentPage=await catalogPage(ctx,'tournaments',{limit:100}),ownTournaments=ctx.actor?await ctx.db.all("SELECT DISTINCT t.* FROM tournaments t LEFT JOIN tournament_members tm ON tm.tournament_id=t.id AND tm.status='joined' LEFT JOIN team_members m ON m.team_id=tm.team_id AND m.user_id=? AND m.status='joined' WHERE t.status IN ('open','running') AND (t.creator_id=? OR m.user_id=?)",[ctx.actor.id,ctx.actor.id,ctx.actor.id]):[];
 const tournaments=await mergeOwnCatalog(ctx,'tournaments',publicTournamentPage.items,ownTournaments);
 const explicitCity=ctx.discoveryCity?canonicalTurkishCity(ctx.discoveryCity):null;
 const publicCommunityPage=await catalogPage(ctx,'communities',{limit:100}),ownCommunities=ctx.actor?await ctx.db.all("SELECT DISTINCT c.* FROM communities c LEFT JOIN community_members m ON m.community_id=c.id AND m.user_id=? WHERE c.owner_id=? OR m.status IN ('joined','invited','pending')",[ctx.actor.id,ctx.actor.id]):[];
 const communities=await mergeOwnCatalog(ctx,'communities',publicCommunityPage.items,ownCommunities);
 const publicVenuePage=await catalogPage(ctx,'venues',{limit:100,...(explicitCity?{city:explicitCity}:{})}),venues=publicVenuePage.items;
 const memories=await recentMemories(ctx);
 const result={events,nextEventCursor,nextCatalogCursors:{teams:publicTeamPage.nextCursor,tournaments:publicTournamentPage.nextCursor,communities:publicCommunityPage.nextCursor,venues:publicVenuePage.nextCursor},players,teams,tournaments,communities,venues,memories,serverTime:ctx.now,ratingHistory:[],reliabilityHistory:[],rankings:[],featureFlags:await ctx.db.all('SELECT name,enabled FROM feature_flags'),profile:null,userId:null,threads:[],notifications:[],ledger:[],venuePayments:[],joinRequests:[],teamJoinRequests:[],challenges:[],results:[],submittedFeedbackTargets:[],supportRequests:[],reports:[],removedEventIds:[],removedEventMembers:[],removedTeamMembers:[],joinedEventIds:[],checkedInEventIds:[],waitlist:[],invitedPlayerIds:[],registeredTournamentIds:[],joinedCommunityIds:[],requestedCommunityIds:[],blockedUserIds:[],blockedThreadIds:[],wallet:{balance:0,locked:0},privacy:{},notificationPrefs:{}};
 result.rankings=await rankingRows(ctx);
 const localRanks=new Map();if(ctx.actor&&ctx.ownProfileRow){const own=json(ctx.ownProfileRow.payload);for(const skill of own.skills){const rank=result.rankings.filter(r=>r.sport===skill.sport&&sameTurkishPlace(r.city,own.city)&&sameTurkishPlace(r.area,own.area)).findIndex(r=>r.userId===ctx.actor.id);localRanks.set(skill.sport,rank<0?null:rank+1);}}
 result.rankings=result.rankings.slice(0,500);
 const playerIdSet=new Set(players.map(p=>p.id));
 const publicRefs=[...new Set([...events.flatMap(e=>[e.hostId,...e.participantIds]),...teams.flatMap(t=>[t.captainId,...t.memberIds])])].filter(id=>!playerIdSet.has(id));
 if(publicRefs.length){await preloadPublicPlayers(ctx,publicRefs);for(const id of publicRefs){playerIdSet.add(id);players.push(ctx.publicPlayers.get(id));}}
 if(!ctx.actor)return result;
 const legal=await legalConfiguration(ctx);
 result.legalAcceptanceRequired=ctx.config.production&&!await ctx.db.get('SELECT id FROM legal_acceptances WHERE user_id=? AND terms_version=? AND privacy_version=?',[ctx.actor.id,legal.documents.terms.version??'',legal.documents.privacy.version??'']);
 const userId=ctx.actor.id,profileRow=ctx.ownProfileRow;result.userId=userId;result.role=ctx.actor.role;result.profile=profileRow?{...json(profileRow.payload),version:profileRow.version}:null;if(result.profile)result.profile.skills=result.profile.skills.map(skill=>({...skill,localRank:localRanks.get(skill.sport)??null}));result.wallet=await wallet(ctx);result.myFees={team:await creationFee(ctx,'team'),community:await creationFee(ctx,'community')};result.privacy=json(prefs.privacy);result.notificationPrefs=json(prefs.notifications);
 result.removedEventIds=(await ctx.db.all("SELECT event_id FROM event_members WHERE user_id=? AND status='removed'",[userId])).map(r=>r.event_id);
 result.removedEventMembers=await ctx.db.all("SELECT m.event_id,m.user_id FROM event_members m JOIN events e ON e.id=m.event_id WHERE e.host_id=? AND m.status='removed' AND e.starts_at>?",[userId,ctx.now]);
 result.removedTeamMembers=await ctx.db.all("SELECT m.team_id,m.user_id FROM team_members m JOIN teams t ON t.id=m.team_id WHERE t.captain_id=? AND m.status='removed'",[userId]);
 result.venueApplications=(await ctx.db.all('SELECT * FROM venue_applications WHERE user_id=? ORDER BY created_at DESC LIMIT 100',[userId])).map(a=>({...json(a.payload),id:a.id,status:a.status,version:a.version,response:a.response,venueId:a.venue_id}));
 result.incomingCommunityInvites=await ctx.db.all("SELECT community_id FROM community_members WHERE user_id=? AND status='invited'",[userId]);
 result.ownedCommunityMembers=await ctx.db.all("SELECT m.community_id,m.user_id FROM community_members m JOIN communities c ON c.id=m.community_id WHERE c.owner_id=? AND m.status='joined'",[userId]);
 result.incomingTeamInvites=await ctx.db.all("SELECT team_id FROM team_invites WHERE user_id=? AND status='pending'",[userId]);
 result.communityRequests=await ctx.db.all("SELECT m.community_id,m.user_id FROM community_members m JOIN communities c ON c.id=m.community_id WHERE c.owner_id=? AND m.status='pending'",[userId]);
 result.ledger=await walletEntries(ctx);
 const membership=await ctx.db.all("SELECT * FROM event_members WHERE user_id=? AND status='joined'",[userId]);result.joinedEventIds=membership.map(m=>m.event_id);result.checkedInEventIds=membership.filter(m=>m.checked_in_at).map(m=>m.event_id);result.waitlist=await ctx.db.all("SELECT * FROM waitlist WHERE user_id=? AND status IN ('waiting','offered')",[userId]);
 result.joinRequests=await ctx.db.all("SELECT * FROM join_requests WHERE scope='event' AND (user_id=? OR scope_id IN (SELECT id FROM events WHERE host_id=?))",[userId,userId]);result.teamJoinRequests=await ctx.db.all("SELECT * FROM join_requests WHERE scope='team' AND (user_id=? OR scope_id IN (SELECT id FROM teams WHERE captain_id=?))",[userId,userId]);
 result.challenges=await ctx.db.all("SELECT * FROM challenges WHERE from_team IN (SELECT team_id FROM team_members WHERE user_id=? AND status='joined') OR to_team IN (SELECT team_id FROM team_members WHERE user_id=? AND status='joined')",[userId,userId]);
 result.results=await ctx.db.all("SELECT r.* FROM results r JOIN event_members m ON m.event_id=r.event_id WHERE m.user_id=? AND m.status='joined'",[userId]);
 for(const record of result.results)record.rating=await ratingStatus(ctx,record);
 result.submittedFeedbackTargets=await ctx.db.all('SELECT event_id,to_id FROM feedback WHERE from_id=?',[userId]);
 const inbox=await chatInbox(ctx);result.threads=inbox.items;result.nextThreadCursor=inbox.nextCursor;result.unreadThreadCount=inbox.unreadThreadCount;result.blockedThreadIds=inbox.items.filter(t=>t.locked&&t.type==='DIRECT').map(t=>t.id);
 result.blockedUserIds=(await ctx.db.all('SELECT target_id FROM blocks WHERE user_id=?',[userId])).map(r=>r.target_id);
 const notificationFeed=await notificationPage(ctx,{limit:100});result.notifications=notificationFeed.items;result.nextNotificationCursor=notificationFeed.nextCursor;result.unreadNotificationCount=notificationFeed.unreadCount;
 for(const b of await ctx.db.all(`SELECT b.*,s.venue_id,s.payload,s.starts_at,p.status AS payment_status,v.payload AS venue_payload FROM bookings b JOIN venue_slots s ON s.id=b.slot_id JOIN venue_payments p ON p.booking_id=b.id JOIN venues v ON v.id=s.venue_id WHERE b.user_id=? AND (b.status IN ('pending','confirmed') OR b.id IN (SELECT id FROM bookings WHERE user_id=? ORDER BY created_at DESC,id DESC LIMIT 100)) ORDER BY b.created_at DESC`,[userId,userId])){result.venuePayments.push({id:b.id,venue:json(b.venue_payload).name,description:`${json(b.payload).court} · ${dateLabel(b.starts_at)} ${timeLabel(b.starts_at)}`,amountMinor:b.amount_minor,amountTry:Math.ceil(b.amount_minor/100),method:'Tesiste ödeme',time:dateLabel(b.created_at),bookingStatus:b.status,status:b.payment_status==='refunded'?'REFUNDED':b.status==='cancelled'?'CANCELLED':b.payment_status==='paid'?'PAID':'PENDING',bookingKey:`${b.venue_id}:${b.slot_id}`,venueId:b.venue_id,startsAtEpochMillis:Number(b.starts_at),cancellationDeadline:Number(b.cancellation_deadline)});}
 result.venueReviews=await ctx.db.all('SELECT id,booking_id,rating,comment,status,version FROM venue_reviews WHERE user_id=?',[userId]);
 if(result.venueReviews.some(r=>r.status==='rejected')){
  const reviewReasons=new Map(),rejIds=result.venueReviews.filter(r=>r.status==='rejected').map(r=>r.id);
  for(const a of await ctx.db.all(`SELECT target_id,metadata FROM audit_log WHERE action='admin.venue.review' AND target_id IN (${rejIds.map(()=>'?').join(',')}) ORDER BY created_at DESC,id DESC`,rejIds))if(!reviewReasons.has(a.target_id))reviewReasons.set(a.target_id,json(a.metadata).reason??null);
  for(const review of result.venueReviews)if(reviewReasons.has(review.id))review.reason=reviewReasons.get(review.id);
 }
 result.supportRequests=await ctx.db.all('SELECT id,subject,message,category,status FROM support_requests WHERE user_id=? ORDER BY created_at DESC LIMIT 100',[userId]);
 const replies=await ctx.db.all("SELECT a.target_id,a.metadata,a.created_at FROM audit_log a JOIN support_requests s ON s.id=a.target_id WHERE s.user_id=? AND a.action='admin.support.resolve' ORDER BY a.created_at DESC,a.id DESC",[userId]);
 const photoDecisions=await ctx.db.all("SELECT target_id,metadata,created_at FROM audit_log WHERE target_id=? AND action='admin.verification.photo' ORDER BY created_at DESC,id DESC LIMIT 50",[userId]);
 for(const request of result.supportRequests){
  const reply=replies.find(r=>r.target_id===request.id);
  const photoReply=!reply&&request.category==='Fotoğraf doğrulaması'?photoDecisions.find(a=>{const m=json(a.metadata);return m.requestId===request.id||(m.uploadId&&request.message.includes(m.uploadId));}):null;
  const decision=reply??photoReply;
  const decisionMeta=decision?json(decision.metadata):null;
  request.response=decisionMeta?(decisionMeta.response??decisionMeta.reason??null):null;
  request.respondedAt=decision?Number(decision.created_at):null;
 }
 result.reports=await ctx.db.all('SELECT id,target_id AS target,reason,details,status FROM reports WHERE user_id=? ORDER BY created_at DESC LIMIT 100',[userId]);
 if(result.reports.length){
  const reportDecisions=new Map(),repIds=result.reports.map(r=>r.id);
  for(const a of await ctx.db.all(`SELECT target_id,metadata FROM audit_log WHERE action='admin.report.resolve' AND target_id IN (${repIds.map(()=>'?').join(',')}) ORDER BY created_at DESC,id DESC`,repIds))if(!reportDecisions.has(a.target_id))reportDecisions.set(a.target_id,json(a.metadata).reason??null);
  for(const rep of result.reports)if(reportDecisions.has(rep.id))rep.resolutionReason=reportDecisions.get(rep.id);
 }
 result.registeredTournamentIds=(await ctx.db.all("SELECT DISTINCT tournament_id FROM tournament_members tm JOIN team_members m ON m.team_id=tm.team_id WHERE m.user_id=? AND m.status='joined' AND tm.status='joined'",[userId])).map(r=>r.tournament_id);result.invitedPlayerIds=(await ctx.db.all("SELECT i.user_id FROM team_invites i JOIN teams t ON t.id=i.team_id WHERE t.captain_id=? AND i.status='pending'",[userId])).map(r=>r.user_id);
 const cm=await ctx.db.all('SELECT * FROM community_members WHERE user_id=?',[userId]);result.joinedCommunityIds=cm.filter(m=>m.status==='joined').map(m=>m.community_id);result.requestedCommunityIds=cm.filter(m=>m.status==='pending').map(m=>m.community_id);
 const challengeTeamIds=[...new Set(result.challenges.flatMap(c=>[c.from_team,c.to_team]))];
 const challengeCaptains=challengeTeamIds.length?(await ctx.db.all(`SELECT captain_id FROM teams WHERE id IN (${challengeTeamIds.map(()=>'?').join(',')})`,challengeTeamIds)).map(t=>t.captain_id):[];
 const teamRosterIds=result.teams.flatMap(t=>[t.captainId,t.coCaptainId,...(t.memberIds??[]),...(t.substituteIds??[])]).filter(Boolean);
 const tournamentPlayerIds=result.tournaments.flatMap(t=>[t.creatorId,...(t.registrations??[]).flatMap(r=>[r.captainId,...(r.rosterIds??[])])]).filter(Boolean);
 const referencedPlayers=[...result.blockedUserIds,...result.removedEventMembers.map(m=>m.user_id),...result.removedTeamMembers.map(m=>m.user_id),...result.ownedCommunityMembers.map(m=>m.user_id),...result.communityRequests.map(m=>m.user_id),...result.joinRequests.map(m=>m.user_id),...result.teamJoinRequests.map(m=>m.user_id),...result.threads.flatMap(t=>t.memberIds),...challengeCaptains,...teamRosterIds,...tournamentPlayerIds];
 const missingRefs=[...new Set(referencedPlayers)].filter(id=>id&&!playerIdSet.has(id));
 if(missingRefs.length){await preloadPublicPlayers(ctx,missingRefs);for(const id of missingRefs){playerIdSet.add(id);players.push(ctx.publicPlayers.get(id));}}
 result.ratingHistory=await ctx.db.all('SELECT * FROM rating_history WHERE user_id=? ORDER BY created_at DESC LIMIT 100',[userId]);
 result.reliabilityHistory=(await ctx.db.all('SELECT h.*,e.payload AS event_payload FROM reliability_history h JOIN events e ON e.id=h.event_id WHERE h.user_id=? ORDER BY h.created_at DESC,h.id DESC LIMIT 100',[userId])).map(h=>({...h,date:dateLabel(h.created_at),detail:json(h.event_payload).title}));
 result.matchHistory=(await ctx.db.all("SELECT e.id,e.sport,e.payload AS event_payload,e.starts_at,m.side,r.payload AS score,h.delta FROM event_members m JOIN events e ON e.id=m.event_id JOIN results r ON r.event_id=e.id LEFT JOIN rating_history h ON h.event_id=e.id AND h.user_id=m.user_id WHERE m.user_id=? AND m.status='joined' AND m.checked_in_at IS NOT NULL AND r.status='verified' ORDER BY e.starts_at DESC,e.id DESC LIMIT 100",[userId])).map(m=>{const score=json(m.score),event=json(m.event_payload),difference=score.homeScore-score.awayScore;return{id:m.id,sport:m.sport,title:event.title,date:dateLabel(m.starts_at),score:`${score.homeScore} – ${score.awayScore}`,won:!['home','away'].includes(m.side)||difference===0?null:m.side==='home'?difference>0:difference<0,mmrDelta:Number(m.delta??0),mode:event.mode,verified:true};});
 const discovery=await ctx.db.get('SELECT payload FROM discovery_preferences WHERE user_id=?',[userId]);result.discovery=discovery?json(discovery.payload):null;
 result.progression=await progression(ctx,userId);if(result.profile)result.profile.streakWeeks=result.progression.streakWeeks;
 result.deletionRequest=await ctx.db.get("SELECT status,execute_after FROM deletion_requests WHERE user_id=? AND status='pending'",[userId]);
 result.subscription=await ctx.db.get('SELECT product_id,status,expires_at FROM subscriptions WHERE user_id=? AND status=? AND expires_at>?',[userId,'active',ctx.now]);return result;
}
export async function messagesPage(ctx,threadId,before,limit=50){await assertThread(ctx,threadId);const size=Math.min(100,Math.max(1,Number(limit)||50));let cursor=null;try{if(before)cursor=JSON.parse(Buffer.from(before,'base64url').toString());}catch{ensure(false,400,'INVALID_CURSOR','Sayfa bilgisi geçersiz.');}if(cursor)ensure(Array.isArray(cursor)&&[2,3].includes(cursor.length)&&(cursor.length===2||Number.isSafeInteger(cursor[2])&&cursor[2]>0)&&Number.isSafeInteger(cursor[0])&&typeof cursor[1]==='string',400,'INVALID_CURSOR','Sayfa bilgisi geçersiz.');const rows=await chatMessageRows(ctx,threadId,{before:cursor,limit:size+1});const items=rows.slice(0,size),last=items.at(-1);return{items:await Promise.all(items.reverse().map(m=>messageView(ctx,m))),nextCursor:rows.length>size?Buffer.from(JSON.stringify([Number(last.created_at),last.id,Number(last.sequence)])).toString('base64url'):null};}

export async function messageView(ctx,m){return{id:m.id,senderId:m.sender_id,senderName:(await publicPlayer(ctx,m.sender_id)).name,...await messageContent(ctx,m),time:timeLabel(m.created_at),day:messageDayFormat.format(Number(m.created_at)),createdAt:Number(m.created_at),isMine:m.sender_id===ctx.actor?.id};}

async function walletEntries(ctx) {
 const userId = ctx.actor.id;
 return (await ctx.db.all('SELECT * FROM wallet_entries WHERE user_id=? ORDER BY created_at DESC,id DESC LIMIT 200',[userId])).map(r=>({id:r.id,type:r.kind,amount:r.amount,lockedDelta:r.locked_delta,description:r.description,time:dateLabel(r.created_at),ref:r.ref,idempotencyKey:r.dedupe}));
}

async function notificationFields(ctx) {
 const page = await notificationPage(ctx, {limit:100});
 return {notifications:page.items, unreadNotificationCount:page.unreadCount, nextNotificationCursor:page.nextCursor};
}

// Only project the data that these commands can change. Unsupported operations
// and replays use the full authorized projection.
export async function commandChanges(ctx, operation, payload, result) {
 const fields = {};
 let event;
 let threadId;
 if (operation === 'event.create' || operation === 'event.join') {
   const eventId = operation === 'event.create' ? result.id : payload.eventId;
   event = await eventView(ctx, await row(ctx, 'events', 'id', eventId));
   threadId = (await ctx.db.get('SELECT id FROM threads WHERE event_id=?', [eventId]))?.id;
   if (operation === 'event.join') {
     const userId = ctx.actor.id;
     fields.waitlist = await ctx.db.all("SELECT * FROM waitlist WHERE user_id=? AND status IN ('waiting','offered')", [userId]);
     fields.joinRequests = await ctx.db.all("SELECT * FROM join_requests WHERE scope='event' AND (user_id=? OR scope_id IN (SELECT id FROM events WHERE host_id=?))", [userId,userId]);
     Object.assign(fields, await notificationFields(ctx));
   }
   fields.wallet = await wallet(ctx);
   fields.ledger = await walletEntries(ctx);
 } else if (['chat.read', 'chat.mute', 'chat.send'].includes(operation)) {
   threadId = payload.threadId;
 } else if (['memory.like', 'memory.create', 'memory.delete', 'memory.update', 'memory.comment'].includes(operation)) {
   fields.memories = await recentMemories(ctx);
   threadId = payload.shareThreadId;
 } else if (['notification.read','notification.clear'].includes(operation)) {
   Object.assign(fields, await notificationFields(ctx));
 } else if (!['device.register','device.remove'].includes(operation)) {
   return null;
 }
 const thread = threadId ? await chatDetail(ctx, threadId) : null;
 if (thread) fields.unreadThreadCount = thread.unreadThreadCount;
 return { userId: ctx.actor.id, fields, event, thread };
}
