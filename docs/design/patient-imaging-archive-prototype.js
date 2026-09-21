'use strict';
// Standalone design prototype. No patient data, API calls, uploads, or model requests.
const profiles = { HEAD_CT: '头颅 CT', CHEST_CT: '胸部 CT', ECG_12LEAD: '十二导联心电图', ABDOMINAL_US: '腹部超声' };
const patients = [
  { id: 'DEMO-001', name: '林示例', age: 56, sex: '男', phone: '演示-0001', count: 6 },
  { id: 'DEMO-002', name: '陈示例', age: 42, sex: '女', phone: '演示-0002', count: 2 },
  { id: 'DEMO-003', name: '林示例', age: 31, sex: '女', phone: '演示-0003', count: 0 },
  { id: 'DEMO-004', name: '周示例', age: 52, sex: '男', phone: '演示-0004', count: 2 }
];
const exams = [
  { id:'CT-0921', patient:'DEMO-001', profile:'HEAD_CT', date:'2026-09-21', region:'头颅 · 脑窗', report:'左侧基底节区低密度影。仅记录所选切片内的所见，需结合完整序列。', count:8, actual:true, finding:'左侧基底节区低密度影', status:'归档' },
  { id:'US-0905', patient:'DEMO-001', profile:'ABDOMINAL_US', date:'2026-09-05', region:'肝脏 · 纵切面', report:'所提供肝脏图像可见局灶性回声改变；其他器官未提供。', count:4, actual:true, finding:'肝脏局灶性回声改变', status:'归档' },
  { id:'CT-0810', patient:'DEMO-001', profile:'HEAD_CT', date:'2026-08-10', region:'头颅 · 脑窗', report:'左侧基底节区低密度影。本次为部分切片资料，未作全脑排除结论。', count:6, actual:true, finding:'左侧基底节区低密度影', status:'归档' },
  { id:'CT-0703', patient:'DEMO-001', profile:'HEAD_CT', date:'2026-07-03', region:'头颅 · 窗位待核对', report:'已归档报告文字可供查阅，上传图片缺少明确窗位信息。', count:3, actual:false, finding:'资料有限，待核对', status:'归档' },
  { id:'US-0620', patient:'DEMO-001', profile:'ABDOMINAL_US', date:'2026-06-20', region:'左肾 · 长轴切面', report:'本次仅提供左肾图像，未提供肝脏图像。', count:3, actual:true, finding:'左肾图像资料', status:'归档' },
  { id:'ECG-0202', patient:'DEMO-001', profile:'ECG_12LEAD', date:'2026-02-02', region:'十二导联 · 25 mm/s · 10 mm/mV', report:'设备打印心率 72 次/分，已由医生核对。', count:1, actual:true, finding:'窦性心律，设备参数已核对', status:'归档' },
  { id:'CH-0918', patient:'DEMO-002', profile:'CHEST_CT', date:'2026-09-18', region:'右肺上叶 · 肺窗 · 平扫', report:'右肺上叶可见结节影；本次未提供可靠测量标记。', count:8, actual:true, finding:'右肺上叶结节影', status:'归档' },
  { id:'CH-0718', patient:'DEMO-002', profile:'CHEST_CT', date:'2026-07-18', region:'右肺上叶 · 肺窗 · 平扫', report:'右肺上叶可见结节影；完整纵隔窗未提供。', count:6, actual:true, finding:'右肺上叶结节影', status:'归档' },
  { id:'ECG-0919', patient:'DEMO-004', profile:'ECG_12LEAD', date:'2026-09-19', region:'十二导联 · 25 mm/s · 10 mm/mV', report:'设备打印心率72次/分，医生已核对。', count:1, actual:true, finding:'设备打印心率72次/分，医生已核对', status:'归档' },
  { id:'ECG-0801', patient:'DEMO-004', profile:'ECG_12LEAD', date:'2026-08-01', region:'十二导联 · 25 mm/s · 5 mm/mV', report:'设备打印心率70次/分；增益5 mm/mV。', count:1, actual:true, finding:'设备打印心率70次/分，医生已核对', status:'归档' }
];
const draftExam = { ...exams[0], id:'CT-DRAFT', date:'2026-09-21', status:'录入中', count:8 };
const state = { screen:'archive', patient:'DEMO-001', query:'', profile:'ALL', days:'90', relatedOnly:false, current:'CT-0921', baseline:'CT-0810', origin:'archive', tab:'image', ai:'idle', page:0, items:[], generation:0, acknowledged:false, findingsConfirmed:true, dateConfirmed:true, report:'所选切片示左侧基底节区低密度影。\n请结合完整检查序列及临床资料。', applied:false, scenario:'normal', sources:{}, zoom:{baseline:1,current:1}, pan:{baseline:{x:0,y:0},current:{x:0,y:0}}, attachment:{baseline:0,current:0}, imagePage:{baseline:1,current:1} };
const $ = selector => document.querySelector(selector);
const esc = value => String(value).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const exam = id => id === draftExam.id ? draftExam : exams.find(e => e.id === id);
const dayGap = (a,b) => Math.round(Math.abs(Date.parse(a.date)-Date.parse(b.date))/86400000);
const patientExams = () => exams.filter(e=>e.patient === state.patient);
function related(a,b,days=state.days) { return !!a && !!b && a.patient===b.patient && a.id!==b.id && a.profile===b.profile && (days==='ALL'||dayGap(a,b)<=Number(days)); }
function relatedCandidates(current) { return patientExams().filter(e=>related(current,e)); }
function comparability(){
  const a=exam(state.baseline),b=exam(state.current);
  if(!a||!b||a.id===b.id||a.patient!==b.patient||a.profile!==b.profile) return {kind:'blocked',label:'不可比较',reason:'需选择同一患者、同一检查类型的两次不同检查。'};
  if(a.profile==='ABDOMINAL_US'&&a.region.split(' · ')[0]!==b.region.split(' · ')[0])return {kind:'blocked',label:'不可比较',reason:`前次为${a.region.split(' · ')[0]}，本次为${b.region.split(' · ')[0]}，缺少共同器官覆盖。可以浏览原图，不能判断前后变化。`};
  if(state.scenario==='unknown'||!a.actual||!b.actual||a.region.includes('待核对')||b.region.includes('待核对'))return {kind:'unknown',label:'待核对',reason:'资料中存在窗位或真实采集日期不明的检查。请核对原始资料后再启动前后分析。'};
  if(state.scenario==='comparable')return {kind:'ready',label:'可比较',reason:'演示条件：医生已核对相同部位、窗位、覆盖范围和真实检查先后顺序。'};
  if(a.profile==='ECG_12LEAD')return {kind:'partial',label:'部分可比较',reason:'走纸速度一致，但增益不同（前次5、本次10 mm/mV），振幅不可直接比较；仅对照医生已核对的设备参数。'};
  return {kind:'partial',label:'部分可比较',reason:a.profile==='CHEST_CT'?'肺窗及目标位置相符；需人工确认是同一结节。缺少标尺，不计算直径变化。':'同为头颅脑窗，已记录相同异常部位；仅能比较选中切片，不能推断全脑病灶新增或消失。'};
}
function svg(profile, page=1, variant=0){
  const label='<text x="240" y="292" text-anchor="middle" fill="#739082" font-size="10">示意影像 · 非真实检查</text>';
  let content='';
  if(profile==='HEAD_CT') content=`<ellipse cx="240" cy="148" rx="103" ry="125" fill="#b8c0bf"/><ellipse cx="240" cy="148" rx="93" ry="115" fill="#4e5b58"/><ellipse cx="240" cy="146" rx="87" ry="108" fill="#87938e"/><path d="M238 45C207 68 254 97 226 116S214 165 236 181L239 249M246 45C270 70 231 90 253 120S264 163 246 183L243 249" stroke="#46534d" stroke-width="4" fill="none"/><path d="M220 117l-11 30 15 12 10-25m28-17 11 30-15 12-10-25" fill="#354940"/><g fill="none" stroke="#687b70" stroke-width="3"><path d="M175 79q33-5 26 28t-37 22m22 48q-27 14 8 39m105-137q-30-5-22 26t35 24m-20 46q28 17-7 42"/><path d="M181 62q25 20 15 35m-42 66q38-13 43 10m84-111q-26 17-17 35m51 67q-39-12-45 10"/></g><ellipse cx="${273+page%3}" cy="${151+page*2}" rx="${12+variant}" ry="8" fill="#53665a"/><text x="116" y="153" fill="#a7bcaf" font-size="14">R</text><text x="359" y="153" fill="#a7bcaf" font-size="14">L</text>`;
  else if(profile==='CHEST_CT')content='<ellipse cx="240" cy="145" rx="163" ry="108" fill="#8b9690"/><ellipse cx="167" cy="140" rx="56" ry="76" fill="#25352e"/><ellipse cx="309" cy="140" rx="56" ry="76" fill="#25352e"/><ellipse cx="240" cy="167" rx="36" ry="48" fill="#65746b"/><g stroke="#7a8a7d" fill="none"><path d="M160 81l16 61-38 34m38-34 18 47M318 80l-20 67 39 25m-39-25-13 48"/></g><circle cx="156" cy="102" r="8" fill="#c4cfc6"/>';
  else if(profile==='ECG_12LEAD'){content='<rect x="25" y="45" width="430" height="200" fill="#f2f3e9"/>';for(let i=0;i<20;i++)content+=`<path d="M25 ${45+i*10}H455" stroke="#e9cfc8" stroke-width=".5"/>`;for(let i=0;i<43;i++)content+=`<path d="M${25+i*10} 45V245" stroke="#e9cfc8" stroke-width=".5"/>`;for(let i=0;i<3;i++)content+=`<path d="M40 ${85+i*65}h25l7-5 6 5h15l5-22 7 38 6-16h28l8-7 8 7h36l5-22 7 38 6-16h30l8-7 8 7h37l5-22 7 38 6-16h37l8-7 8 7h37" stroke="#405448" fill="none" stroke-width="1.5"/>`;}
  else content='<path d="M240 35L90 238Q240 285 390 238Z" fill="#69736f"/><path d="M240 61L123 224Q240 252 357 224Z" fill="#475b4f"/><ellipse cx="241" cy="187" rx="58" ry="29" fill="#849488"/><ellipse cx="260" cy="180" rx="17" ry="12" fill="#263f31"/><g stroke="#a9bbad" stroke-dasharray="2 3"><path d="M144 206l182-47M165 139l138 78"/></g>';
  return `<svg viewBox="0 0 480 310" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="${profiles[profile]}虚构示意图，第${page}页"><rect width="480" height="310" fill="#101c19"/><text x="20" y="23" fill="#8caa99" font-size="10">DEMO / ${profile} / ${String(page).padStart(2,'0')}</text>${content}${label}</svg>`;
}
function resetSources(){ for(const side of ['baseline','current']){const e=exam(state[side]);state.sources[side]=e?Array.from({length:Math.min(e.count,2)},(_,i)=>i+1):[];state.imagePage[side]=1;state.attachment[side]=0;state.zoom[side]=1;state.pan[side]={x:0,y:0};}state.acknowledged=false; }
function invalidate(message){state.generation++;if(state.applied)state.reportNeedsReview=true;if(['review','confirmed','running','failed','stale'].includes(state.ai)){state.ai='stale';state.applied=false;if(message)toast(message);} }
function setPair(side,id){if(state[side]===id)return;invalidate('对比资料已变更，旧分析已过期');state.comparisonKey=null;state[side]=id;resetSources();render();}
function toast(message){$('#toast').textContent=message;$('#toast').classList.add('show');clearTimeout(toast.timer);toast.timer=setTimeout(()=>$('#toast').classList.remove('show'),3300);}
function render(){
  const selectionOpen=$('.selection-box')?.open;
  $('#breadcrumb').textContent=state.screen==='compare'?'前后影像对比':state.screen==='record'?'检查结果录入':'患者档案';
  $('#nav-record').classList.toggle('active',state.screen==='record');$('#nav-archive').classList.toggle('active',state.screen!=='record');
  $('#app').innerHTML=state.screen==='compare'?comparisonPage():state.screen==='record'?recordPage():archivePage();
  $('#scenario').value=state.scenario;
  // Restore controlled select values after rebuilding the DOM.
  for(const side of ['baseline','current']){
    const pageSelect=$(`[data-control="page"][data-side="${side}"]`);
    const attachmentSelect=$(`[data-control="attachment"][data-side="${side}"]`);
    if(pageSelect)pageSelect.value=String(state.imagePage[side]);
    if(attachmentSelect)attachmentSelect.value=String(state.attachment[side]);
  }
  for(const [selector,value] of [['#profile-filter',state.profile],['#days-filter',state.days],['#related-filter',state.relatedOnly?'related':'all']]){
    const select=$(selector);if(select)select.value=value;
  }
  if(selectionOpen&&$('.selection-box'))$('.selection-box').open=true;
  if(state.screen==='record'&&state.reportNeedsReview){const note=$('.record-form .subtle-note');note.textContent='对比依据已变化：报告中此前采用的对比段待复核，请重新对比并手工核对旧段落。';note.classList.add('over-limit');}
}
function archivePage(){
  const p=patients.find(p=>p.id===state.patient),q=state.query.toLowerCase();
  const list=patients.filter(p=>[p.id,p.name,p.phone].some(v=>v.toLowerCase().includes(q)));
  return `<div class="page-heading"><div><div class="eyebrow">PATIENT IMAGING ARCHIVE</div><h1>患者影像档案</h1><p>把每一次检查连起来，让变化有据可查。</p></div><div class="row"><span class="badge green">院内历史资料</span><button data-action="record">进入检查录入 ↗</button></div></div><div class="archive-layout"><aside class="card patients"><h3>患者列表 <small> ${patients.length}</small></h3><input id="patient-search" placeholder="姓名 / 手机号 / 患者 ID" aria-label="搜索患者" value="${esc(state.query)}"><small class="search-hint">仅展示演示患者 · 同名患者按 ID 区分</small><div class="patient-list">${list.map(x=>`<button class="patient ${x.id===state.patient?'selected':''}" data-action="patient" data-id="${x.id}"><span class="avatar">${x.name[0]}</span><span class="patient-text"><strong>${x.name}</strong><small>${x.sex} · ${x.age}岁 · ${x.id}</small><small>${exams.find(e=>e.patient===x.id)?.date||'暂无历史检查'}</small></span><span class="count">${x.count}次</span></button>`).join('')||'<div class="empty"><p>没有匹配患者</p></div>'}</div><div class="panel-footer">历史报告与原始附件按检查归档</div></aside><section>${p?patientTimeline(p):'<div class="card empty"><div class="empty-icon">▤</div><h2>选择一位患者</h2><p>查看历次检查与影像，建立本次对比。</p></div>'}</section></div>`;
}
function patientTimeline(p){
  const all=patientExams(),current=exam(state.current),candidates=relatedCandidates(current);
  const visible=all.filter(e=>(state.profile==='ALL'||e.profile===state.profile)&&(state.days==='ALL'||dayGap({date:'2026-09-21'},e)<=Number(state.days))&&(!state.relatedOnly||all.some(other=>related(e,other))));
  return `<div class="card patient-header"><div class="row"><span class="avatar">${p.name[0]}</span><div><h2>${p.name} <span class="badge">虚构患者</span></h2><div class="patient-meta">${p.sex} · ${p.age}岁　患者 ID ${p.id}　${p.phone}</div></div></div><div class="stats"><div><b>${all.length}</b><small>历史检查</small></div><div><b>${all.reduce((sum,e)=>sum+e.count,0)}</b><small>归档图像 / 页</small></div><div><b>${new Set(all.map(e=>e.profile)).size}</b><small>检查类型</small></div></div></div>${!all.length?'<div class="card empty"><div class="empty-icon">▧</div><h2>尚无历史影像</h2><p>检查完成后，原始附件与最终报告将在这里归档。<br>首版仅收录本系统检查，不提供外部导入。</p></div>':`<div class="filters"><select id="profile-filter" aria-label="检查类型"><option value="ALL">全部检查类型</option>${Object.entries(profiles).map(([k,v])=>`<option value="${k}" ${state.profile===k?'selected':''}>${v}</option>`).join('')}</select><select id="days-filter" aria-label="关联时间范围">${['30','90','180','365','ALL'].map(d=>`<option value="${d}" ${state.days===d?'selected':''}>${d==='ALL'?'全部时间':`近 ${d} 天`}</option>`).join('')}</select><select id="related-filter" aria-label="关联状态"><option value="all">全部记录</option><option value="related" ${state.relatedOnly?'selected':''}>有同类可选记录</option></select><span class="muted">${visible.length} 次检查 · 时间范围非随访建议</span></div>${current&&candidates.length?`<div class="notice"><span class="notice-icon">⇄</span><div class="grow"><strong>${state.days==='ALL'?'全部时间':`近 ${state.days} 天`}找到 ${candidates.length} 次同类历史检查</strong><p>针对 ${current.date} 的${profiles[current.profile]}，优先核对相同部位和成像条件。</p><details><summary>查看关联依据及缺口</summary>相同患者 ID ${p.id}；相同检查配置 ${current.profile}；处于所选时间范围。<br>${candidates.map(e=>`${e.date}：${e.region}${e.actual?'':'；当前日期来自报告完成时间，实际采集时间待核对'}`).join('<br>')}<br>相关性不等于可比较性，不生成相似度百分比。</details></div></div>`:''}<div class="timeline">${visible.map(e=>examCard(e)).join('')||'<div class="card empty"><h2>此范围内没有记录</h2><p>可调整检查类型或扩大时间范围。</p></div>'}</div>${pairTray()}`}`;
}
function examCard(e){const chosen=state.current===e.id?'本次':state.baseline===e.id?'前次基线':'';return `<article class="card exam-card ${chosen?'chosen':''}"><div class="row between"><span class="exam-date">${e.date} <small>· ${e.actual?'采集日期（演示已核对）':'报告完成日期 · 采集时间待核对'}</small></span><span class="badge ${chosen?'green':''}">${chosen||'已归档'}</span></div><div class="row exam-title"><h3>${profiles[e.profile]}</h3><span class="badge">${e.region}</span></div><div class="exam-content"><button class="thumb" data-action="detail" data-id="${e.id}" aria-label="查看${e.id}原图">${svg(e.profile)}</button><div><p>${e.report}</p><small>原始图像 / PDF 页 ${e.count}　·　${e.id}　·　医生已提交报告</small></div></div><div class="exam-actions"><small>归档内容：原图、最终报告、已采用 AI 内容</small><div class="row"><button class="subtle" data-action="detail" data-id="${e.id}">查看影像 / 报告</button><button data-action="set-baseline" data-id="${e.id}" ${state.current===e.id?'disabled':''}>${state.baseline===e.id?'✓ 已设基线':'设为前次'}</button><button data-action="set-current" data-id="${e.id}">${state.current===e.id?'✓ 本次':'设为本次'}</button></div></div></article>`;}
function pairTray(){const a=exam(state.baseline),b=exam(state.current),valid=a&&b&&a.id!==b.id&&a.patient===b.patient&&a.profile===b.profile;return `<div class="pair-tray"><div class="pair-slot"><small>前次 · 基线</small><strong>${a?`${a.date} · ${profiles[a.profile]}`:'请选择历史检查'}</strong></div><span class="pair-arrow">→</span><div class="pair-slot"><small>本次</small><strong>${b?`${b.date} · ${profiles[b.profile]}`:'请选择本次检查'}</strong></div><button class="subtle small" data-action="clear-pair">清空</button><button class="primary" data-action="compare" ${valid?'':'disabled'}>进入对比 →</button>${a&&b&&!valid?'<small class="over-limit">需同患者、同类型的两次检查</small>':''}</div>`;}
function viewer(side){const e=exam(state[side]),previous=side==='baseline',page=state.imagePage[side],z=state.zoom[side],pan=state.pan[side];return `<section class="card viewer"><div class="viewer-head"><div><div class="side-label">${previous?'PREVIOUS / 前次基线':'CURRENT / 本次检查'}</div><b>${e.date} · ${profiles[e.profile]}</b><small>${e.id}　·　${e.actual?'采集日期已核对（演示）':'仅报告完成日期 · 采集时间未知'}</small></div><span class="badge ${previous?'':'green'}">${e.region}</span></div>${state.tab==='image'?`<div class="viewer-tools"><select data-side="${side}" data-control="attachment" aria-label="${previous?'前次':'本次'}附件"><option value="0" ${state.attachment[side]===0?'selected':''}>${e.id}-原始图像组</option><option value="1" ${state.attachment[side]===1?'selected':''}>${e.id}-预览 PDF（同源副本）</option></select><select data-control="page" data-side="${side}" aria-label="${previous?'前次':'本次'}页码">${Array.from({length:e.count},(_,i)=>`<option value="${i+1}" ${page===i+1?'selected':''}>第 ${i+1} ${state.attachment[side]?'页':'张'}</option>`).join('')}</select><button data-action="zoom-out" data-side="${side}" aria-label="${previous?'前次':'本次'}缩小">−</button><button data-action="zoom-in" data-side="${side}" aria-label="${previous?'前次':'本次'}放大">＋</button><button data-action="reset-view" data-side="${side}">复位</button></div><div class="canvas" data-pan="${side}"><div style="width:100%;height:100%;transform:translate(${pan.x}px,${pan.y}px) scale(${z})">${svg(e.profile,page,previous?0:1)}</div></div><div class="viewer-foot"><span>附件 ${state.attachment[side]+1} · 第 ${page} ${state.attachment[side]?'页':'张'} / ${e.count}　缩放 ${Math.round(z*100)}%</span><span>独立缩放 · 拖动平移</span></div>`:`<div class="report-page"><span class="badge">${e.status==='归档'?'最终报告 · 只读':'正在录入 · 未提交'}</span><h3 style="margin-top:16px">${profiles[e.profile]}检查报告</h3><small>来源：${e.id} 的${e.status==='归档'?'医生最终提交报告':'本次医生录入内容'}</small><div class="divider"></div><b>检查所见</b><p>${esc(e.id===draftExam.id?state.report:e.report).replace(/\n/g,'<br>')}</p><b>资料范围与局限</b><p>仅限本次提供图像。未覆盖的结构不推断为正常；既有报告文字不等于独立图像识别。</p><small>报告引用与图像观察分别标记来源。</small></div>`}</section>`;}
function comparisonPage(){
  const a=exam(state.baseline),b=exam(state.current),c=comparability(),total=state.sources.baseline.length+state.sources.current.length;
  return `<button class="back" data-action="back">← 返回${state.origin==='record'?'检查录入':'患者档案'}（保留当前选择）</button><div class="page-heading compare-heading"><div><div class="row"><h1>${profiles[b.profile]} · 前后影像对比</h1><span class="badge ${c.kind==='blocked'?'red':c.kind==='ready'?'green':'amber'}">${c.label}</span></div><div class="compare-meta">${patients.find(p=>p.id===b.patient).name} · ${b.patient}　/　${a.actual&&b.actual?`相隔 ${dayGap(a,b)} 天`:`记录日期相隔 ${dayGap(a,b)} 天，实际间隔待核对`}　/　两次检查 · ${state.origin==='record'?'可应用至本次录入':'历史归档只读'}</div></div><button data-action="swap">交换前后</button></div><div class="notice ${c.kind==='ready'?'':'amber'}"><span class="notice-icon">⇄</span><div class="grow"><strong>${c.label} · ${c.reason}</strong><details><summary>关联依据与检查要求</summary>相同患者 ID；相同 ${b.profile}；${dayGap(a,b)} 天记录间隔。${state.days!=='ALL'&&dayGap(a,b)>Number(state.days)?'已手工选择时间范围外记录。':''}<br>${profileRequirements(b.profile)}<br>左右图并未自动配准；相同页码不代表相同切面。</details></div></div><div class="compare-toolbar"><div class="tabs"><button data-action="tab-image" class="${state.tab==='image'?'active':''}">影像对比</button><button data-action="tab-report" class="${state.tab==='report'?'active':''}">报告对比</button></div><small>前次在左 · 本次在右　｜　独立查看，不自动同步</small></div><div class="comparison-grid">${viewer('baseline')}${viewer('current')}</div><details class="card selection-box"><summary>分析范围：前次 ${state.sources.baseline.length} 张 / 页 ＋ 本次 ${state.sources.current.length} 张 / 页，共 <span class="${total>24?'over-limit':''}">${total} / 24</span>　·　展开选择，预览翻页不会改变分析范围</summary><div class="selection-pages">${['baseline','current'].map(side=>`<div><b>${side==='baseline'?'前次基线':'本次检查'}</b><div class="page-checks">${Array.from({length:exam(state[side]).count},(_,i)=>`<label><input type="checkbox" data-control="source" data-side="${side}" value="${i+1}" ${state.sources[side].includes(i+1)?'checked':''}>${i+1}</label>`).join('')}</div></div>`).join('')}</div><p class="subtle-note">PDF 是同源预览副本，不重复计数。生产实现须按附件 ID＋页码去重；超限要求调整，不能静默截断。</p></details><div class="card compare-preflight"><label><input id="match-confirm" type="checkbox" ${state.acknowledged?'checked':''}>已核对选中影像的对应部位与可比范围</label><label><input id="date-confirm" type="checkbox" ${state.dateConfirmed?'checked':''}>已核对真实采集时间及先后顺序</label><label><input id="findings-confirm" type="checkbox" ${state.findingsConfirmed?'checked':''}>本次所见已由医生确认</label></div>${aiPanel()}`;
}
function profileRequirements(profile){return {HEAD_CT:'头颅 CT：核对部位、侧别、脑窗 / 骨窗及切片覆盖。切面不匹配时不能判定病灶新增或消失。',CHEST_CT:'胸部 CT：核对肺叶 / 肺段、目标位置、窗位和增强条件；同一结节须人工对应，无标尺不推算尺寸。',ECG_12LEAD:'心电图：核对导联、走纸速度、增益和记录质量；校准不一致时不能直接比较振幅，参数须标记设备或医生来源。',ABDOMINAL_US:'腹部超声：核对器官、侧别、切面、测量目标与多普勒条件；不同器官不能判定前后变化。'}[profile];}
function canGenerate(){const c=comparability(),a=exam(state.baseline),b=exam(state.current),n=state.sources.baseline.length+state.sources.current.length;return !['blocked','unknown'].includes(c.kind)&&state.acknowledged&&state.dateConfirmed&&state.findingsConfirmed&&state.sources.baseline.length>0&&state.sources.current.length>0&&n<=24&&a.date<b.date;}
function aiPanel(){
  const labels={idle:'待启动',running:'正在生成',failed:'生成失败',review:'待医生核对',confirmed:'医生已确认',stale:'结果已过期'},c=comparability(),item=state.items[state.page];
  let body='',footer='';
  if(state.ai==='running'){body=`<div class="ai-idle" role="status" aria-live="polite"><div class="spinner"></div><div><h3>正在生成前后对比，请稍候…</h3><p>演示状态切换，不向真实模型发送资料。你仍可查看原图与报告。</p><div class="steps"><span class="${state.phase===0?'active':''}">① 核对所选资料</span><span class="${state.phase===1?'active':''}">② 对照前后所见</span><span class="${state.phase===2?'active':''}">③ 整理证据</span></div></div></div>`;footer='<small>不显示虚假百分比 · 实际产品应展示任务真实状态</small><button data-action="cancel-ai">取消本次演示任务</button>';}
  else if(['review','confirmed'].includes(state.ai)&&item){body=`<div class="result-meta"><div class="row"><span class="badge amber">${item.category}</span><h3>${item.title}</h3><span class="badge">${item.source}</span></div><button class="subtle small danger" data-action="delete-item">删除此项</button></div><div class="result-fields"><div><small>前次 · ${exam(state.baseline).date}</small><p>${esc(item.before)}</p></div><div><small>本次 · ${exam(state.current).date}</small><p>${esc(item.after)}</p></div></div><div class="result-edit"><button class="linkish" data-action="evidence">↗ 查看双侧证据<br>前次 ${item.beforePage} / 本次 ${item.afterPage}</button><textarea id="item-text" aria-label="编辑本条对比摘要">${esc(item.text)}</textarea></div><p class="result-limit">局限：${item.limit}</p>`;footer=`<div class="row"><button class="small" data-action="prev-item" ${state.page===0?'disabled':''} aria-label="上一条结果">←</button><small>${state.page+1} / ${state.items.length} 条</small><button class="small" data-action="next-item" ${state.page===state.items.length-1?'disabled':''} aria-label="下一条结果">→</button></div><div class="row"><button data-action="confirm-ai" ${state.ai==='confirmed'?'disabled':''}>${state.ai==='confirmed'?'✓ 已确认全部保留项':'确认全部保留项'}</button><button class="primary" data-action="apply-ai" ${state.ai!=='confirmed'||state.origin!=='record'||state.applied?'disabled':''}>${state.applied?'已应用':'应用摘要到本次报告'}</button></div>`;}
  else {const failed=state.ai==='failed',stale=state.ai==='stale';body=`<div class="ai-idle"><div class="ai-orb">${failed?'!':stale?'↻':'✧'}</div><div><h3>${failed?'模型连接超时，未生成对比结果':stale?'资料或确认状态已变化，需要重新生成':'让每一条变化，都能回到原始证据'}</h3><p>${failed?'影像、已选范围和手工录入均已保留。可重试或返回手工完成；没有模拟医学兜底结果。':stale?'原来的结果不可继续确认或应用；若已应用过摘要，须重新核对报告中该段内容。':`${c.kind==='blocked'||c.kind==='unknown'?c.reason:'先核对影像对应关系、真实采集顺序与本次所见，再手动启动 AI 对比。'} 结果仅覆盖选定资料，不自动写入报告。`}</p></div></div>`;footer=`<small>${state.origin==='record'?'确认后显式追加摘要，保留医生手工内容。':'历史检查只读；从正在录入的检查发起，才能应用摘要。'}</small><button class="primary" data-action="generate" ${canGenerate()?'':'disabled'}>${failed?'重试 AI 对比':stale?'重新生成对比':'✧ 生成 AI 对比'}</button>`;}
  return `<section class="card ai-panel"><div class="ai-head"><h2><span>✧</span>AI 变化摘要 <small>· 逐条查看，医生核对</small></h2><span class="badge ${state.ai==='confirmed'?'green':state.ai==='failed'?'red':'amber'}">${labels[state.ai]}</span></div><div class="ai-body">${body}</div><div class="ai-foot">${footer}</div></section>`;
}
function recordPage(){return `<div class="page-heading"><div><div class="eyebrow">EXAMINATION WORKSPACE</div><h1>头颅 CT · 检查结果录入</h1><p>林示例 · 男 · 56岁 · DEMO-001　/　CT-DRAFT · 录入中（演示）</p></div><span class="badge amber">尚未提交</span></div><div class="notice"><span class="notice-icon">⇄</span><div class="grow"><strong>近 90 天有 2 次同类历史检查，可对比</strong><p>按同患者、头颅 CT 与时间范围关联，比较前需核对窗位、侧别与切片覆盖。</p></div><button data-action="record-history">选择历史检查 →</button></div><div class="record-grid" style="margin-top:20px"><section class="card record-image"><div class="viewer-head"><div><b>本次影像资料</b><small>原始图像组 · 8 张 · 仅分析所选切片</small></div><span class="badge">脑窗</span></div><div class="canvas">${svg('HEAD_CT')}</div><div class="viewer-foot"><span>示意影像 · 非真实检查</span><span>原始比例显示</span></div></section><section class="card record-form"><h2>检查所见与报告</h2><p class="section-caption">历史对比是独立辅助步骤，由医生决定是否采用。</p><label for="record-findings">本次确认所见</label><textarea id="record-findings" rows="3">${esc(draftExam.finding)}</textarea><label class="row"><input id="record-confirm" type="checkbox" ${state.findingsConfirmed?'checked':''}>已核对并确认本次所见</label><label for="record-report">本次报告 · 手工内容保留</label><textarea id="record-report" rows="9">${esc(state.report)}</textarea><div class="subtle-note">${state.applied?'✓ 已追加经确认的对比摘要。继续编辑后须由医生终审。':'对比结果不会自动写入。可忽略 AI，继续手工录入。'}</div><div class="record-actions"><button data-action="save-local">保留本页草稿</button><button class="primary" data-action="manual-submit">查看提交说明</button></div></section></div>`;}
function showDetails(id){const e=exam(id);$('#detail-content').innerHTML=`<span class="eyebrow">ARCHIVED EXAMINATION</span><h2 id="detail-title">${profiles[e.profile]} · ${e.date}</h2><p class="muted">${e.id} · ${e.region} · ${e.actual?'演示采集日期已核对':'报告完成日期，采集时间未知'}</p><div class="canvas">${svg(e.profile)}</div><h3>最终报告 · 只读</h3><p>${e.report}</p><p class="muted">影像为自绘示意图，不代表真实病例或模型识别能力。原始附件与最终采纳内容在正式系统归档，本页不改写历史报告。</p>`;$('#detail-dialog').showModal();}
function chooseRecordHistory(){$('#detail-content').innerHTML=`<h2 id="detail-title">选择前次检查</h2><p class="muted">当前：CT-DRAFT · 2026-09-21 · 头颅 CT</p>${exams.filter(e=>e.patient===draftExam.patient&&e.profile===draftExam.profile&&e.date<draftExam.date).map(e=>`<div class="card" style="padding:16px;margin-top:14px"><div class="row between"><div><h3>${e.date} · ${e.region}</h3><p>${e.report}</p><small>${e.actual?'实际采集顺序已核对（演示）':'采集日期、窗位均待核对'}</small></div><button data-action="choose-history" data-id="${e.id}" class="primary">选择</button></div></div>`).join('')}`;$('#detail-dialog').showModal();}
function makeItems(){const a=exam(state.baseline),b=exam(state.current),bp=state.sources.baseline[0],cp=state.sources.current[0];
  if(b.profile==='ECG_12LEAD')return [{title:'设备打印心率',category:'参数对照',source:'设备打印 · 医生确认 · 演示',before:a.finding,after:b.finding,text:'医生核对的设备打印心率：前次70次/分，本次72次/分。该数值来自设备参数，非模型波形测量。',beforePage:bp,afterPage:cp,limit:'不同记录时点的心率差异不自动解释为病情变化。'},{title:'波形振幅',category:'无法判断',source:'校准信息 · 演示',before:'增益5 mm/mV',after:'增益10 mm/mV',text:'前后增益不一致，不能直接据显示振幅判断波形变化。',beforePage:bp,afterPage:cp,limit:'本版不进行自动波形计量或校准换算。'}];
  return [{title:'目标区域所见',category:'可见范围内未见明确变化',source:'图像观察 · 演示',before:a.finding,after:b.finding,text:`所选对应图像中，${b.finding}，前后未见明确形态变化；仅限已核对范围。`,beforePage:bp,afterPage:cp,limit:'示意结论仅演示交互。未作自动配准，不能外推至未覆盖结构。'}, {title:'大小变化',category:'无法判断',source:'医生确认事实 · 演示',before:'未提供可比的医生确认测量值',after:'未提供同目标、同方法的确认测量值',text:'缺少同一目标、同一测量方法与单位的确认数值，无法判断大小变化。',beforePage:bp,afterPage:cp,limit:'不依据像素距离推算毫米数；无覆盖资料不能解释为病灶消失。'}];}
function generate(){if(!canGenerate())return;const generation=++state.generation;state.ai='running';state.phase=0;state.applied=false;render();[1,2,3].forEach((phase)=>setTimeout(()=>{if(state.generation!==generation)return;if(phase<3)state.phase=phase;else if(state.scenario==='failure')state.ai='failed';else{state.items=makeItems();state.page=0;state.ai='review';}render();},phase*950));}
function enterComparison(origin){
  const key=`${origin}:${state.baseline}:${state.current}`;
  state.origin=origin;state.screen='compare';
  if(state.comparisonKey!==key){
    state.ai='idle';state.items=[];state.page=0;state.tab='image';state.generation++;
    resetSources();state.dateConfirmed=!!exam(state.baseline)?.actual&&!!exam(state.current)?.actual;
  }
  state.comparisonKey=key;render();window.scrollTo(0,0);
}
const scenarios={normal:'默认 · 患者档案',none:'空态 · 未选择患者',empty:'空态 · 无历史记录',partial:'对比 · 部分可比较',comparable:'对比 · 可比较',unknown:'对比 · 信息待核对',incompatible:'对比 · 器官不匹配',chest:'对比 · 胸部 CT',ecg:'对比 · 心电图校准差异',failure:'AI · 超时失败',review:'AI · 待医生核对',confirmed:'AI · 已确认可应用',stale:'AI · 结果已过期',record:'联动 · 本次检查录入',limit:'范围 · 超过 24 页'};
$('#scenario').innerHTML=Object.entries(scenarios).map(([k,v])=>`<option value="${k}">${v}</option>`).join('');
function setScenario(value){state.generation++;state.comparisonKey=null;draftExam.count=8;state.scenario=value;state.patient='DEMO-001';state.current='CT-0921';state.baseline='CT-0810';state.profile='ALL';state.days='90';state.query='';state.screen='archive';state.ai='idle';state.tab='image';state.origin='archive';state.applied=false;state.findingsConfirmed=true;state.dateConfirmed=true;state.relatedOnly=false;resetSources();
  if(value==='none'){state.patient=null;state.current=null;state.baseline=null;}
  else if(value==='empty'){state.patient='DEMO-003';state.current=null;state.baseline=null;}
  else if(value==='record')state.screen='record';
  else if(value!=='normal'){
    state.screen='compare';
    if(value==='incompatible'){state.current='US-0905';state.baseline='US-0620';}
    if(value==='unknown'){state.baseline='CT-0703';state.dateConfirmed=false;}
    if(value==='chest'){state.patient='DEMO-002';state.current='CH-0918';state.baseline='CH-0718';}
    if(value==='ecg'){state.patient='DEMO-004';state.current='ECG-0919';state.baseline='ECG-0801';}
    if(['confirmed','stale','review'].includes(value)){state.current='CT-DRAFT';state.origin='record';}
    resetSources();state.acknowledged=true;
    if(value==='limit'){// Extra pages exist only in this deliberately oversized demo scenario.
      draftExam.count=26;state.current='CT-DRAFT';state.origin='record';resetSources();state.sources.current=Array.from({length:26},(_,i)=>i+1);
    }else draftExam.count=8;
    if(['confirmed','review','stale'].includes(value)){state.items=makeItems();state.ai=value;state.page=0;}
    if(value==='failure')state.ai='failed';
  }
  if(state.screen==='compare')state.comparisonKey=`${state.origin}:${state.baseline}:${state.current}`;
  render();window.scrollTo(0,0);
}
document.addEventListener('click',event=>{
  const btn=event.target.closest('[data-action]');if(!btn||btn.disabled)return;const action=btn.dataset.action,side=btn.dataset.side,id=btn.dataset.id;
  if(action==='archive'){state.screen='archive';render();}
  if(action==='record'){state.screen='record';render();}
  if(action==='patient'){state.generation++;state.comparisonKey=null;state.patient=id;state.current=patientExams()[0]?.id||null;state.baseline=relatedCandidates(exam(state.current))[0]?.id||null;state.ai='idle';resetSources();render();}
  if(action==='set-current'){if(state.baseline===id)state.baseline=null;setPair('current',id);}
  if(action==='set-baseline')setPair('baseline',id);
  if(action==='clear-pair'){invalidate();state.comparisonKey=null;state.current=null;state.baseline=null;render();}
  if(action==='detail')showDetails(id);
  if(action==='compare')enterComparison('archive');
  if(action==='back'){state.screen=state.origin;render();}
  if(action==='swap'){invalidate('前后检查已交换，请重新核对时间顺序');[state.current,state.baseline]=[state.baseline,state.current];resetSources();state.dateConfirmed=false;render();toast('已交换；本次实际日期须晚于前次，才能生成变化摘要');}
  if(action.startsWith('tab-')){state.tab=action==='tab-image'?'image':'report';render();}
  if(action==='zoom-in'||action==='zoom-out'){state.zoom[side]=Math.max(.5,Math.min(3,state.zoom[side]+(action==='zoom-in'?.25:-.25)));render();}
  if(action==='reset-view'){state.zoom[side]=1;state.pan[side]={x:0,y:0};render();}
  if(action==='generate')generate();
  if(action==='cancel-ai'){state.generation++;state.ai='idle';render();}
  if(action==='prev-item'||action==='next-item'){state.page+=action==='prev-item'?-1:1;render();}
  if(action==='delete-item'){state.items.splice(state.page,1);state.page=Math.max(0,Math.min(state.page,state.items.length-1));state.ai=state.items.length?'review':'idle';state.applied=false;render();}
  if(action==='confirm-ai'){if(state.items.some(item=>!item.text.trim())){toast('请填写摘要或删除空白项后再确认');return;}state.ai='confirmed';render();toast('已确认保留项，尚未写入任何报告');}
  if(action==='evidence'){const item=state.items[state.page];state.tab='image';state.imagePage.baseline=item.beforePage;state.imagePage.current=item.afterPage;render();$('.comparison-grid').scrollIntoView({block:'center',behavior:'smooth'});toast('已定位双侧来源页；页面位置不代表自动配准');}
  if(action==='apply-ai'&&state.ai==='confirmed'&&state.origin==='record'&&!state.applied){state.report+='\n\n【前后对比摘要 · 医生已确认】\n'+state.items.map(x=>x.text).join('\n');state.applied=true;state.screen='record';render();toast('已追加到本次报告，原有手工内容已保留');}
  if(action==='record-history')chooseRecordHistory();
  if(action==='choose-history'){state.patient='DEMO-001';state.baseline=id;state.current='CT-DRAFT';$('#detail-dialog').close();enterComparison('record');}
  if(action==='save-local')toast('草稿保留在本次原型会话内；刷新页面后重置，尚未写入后端');
  if(action==='manual-submit')toast('这是页面设计原型，不执行实际医疗报告提交；正式版本需医生终审');
});
document.addEventListener('change',event=>{const el=event.target,side=el.dataset.side;
  if(el.id==='scenario'){setScenario(el.value);return;}
  if(el.id==='profile-filter'){state.profile=el.value;render();}
  if(el.id==='days-filter'){state.days=el.value;render();}
  if(el.id==='related-filter'){state.relatedOnly=el.value==='related';render();}
  if(el.dataset.control==='attachment'){state.attachment[side]=Number(el.value);render();}
  if(el.dataset.control==='page'){state.imagePage[side]=Number(el.value);render();}
  if(el.dataset.control==='source'){invalidate('分析范围已修改，旧结果已过期');const selected=state.sources[side];state.sources[side]=el.checked?[...selected,Number(el.value)].sort((a,b)=>a-b):selected.filter(v=>v!==Number(el.value));state.acknowledged=false;render();}
  const confirmation={ 'match-confirm':'acknowledged','date-confirm':'dateConfirmed','findings-confirm':'findingsConfirmed','record-confirm':'findingsConfirmed' }[el.id];
  if(confirmation){invalidate('确认状态已变更，需重新生成');state[confirmation]=el.checked;render();}
});
document.addEventListener('input',event=>{const el=event.target;
  if(el.id==='patient-search'){const position=el.selectionStart;state.query=el.value;render();$('#patient-search').focus();$('#patient-search').setSelectionRange(position,position);}
  if(el.id==='record-report')state.report=el.value;
  if(el.id==='record-findings'){draftExam.finding=el.value;invalidate();state.findingsConfirmed=false;const box=$('#record-confirm');if(box)box.checked=false;if(state.reportNeedsReview){const note=$('.record-form .subtle-note');note.textContent='对比依据已变化：报告中此前采用的对比段待复核，请重新对比并手工核对旧段落。';note.classList.add('over-limit');}}
  if(el.id==='item-text'){state.items[state.page].text=el.value;if(state.ai==='confirmed'){state.ai='review';state.applied=false;$('#app .ai-head .badge').textContent='待医生核对';const confirm=$('[data-action="confirm-ai"]');confirm.disabled=false;confirm.textContent='确认全部保留项';$('[data-action="apply-ai"]').disabled=true;}}
});
let dragging=null;
document.addEventListener('pointerdown',event=>{const canvas=event.target.closest('[data-pan]');if(!canvas)return;const side=canvas.dataset.pan;dragging={side,x:event.clientX,y:event.clientY,origin:{...state.pan[side]},canvas};canvas.setPointerCapture(event.pointerId);});
document.addEventListener('pointermove',event=>{if(!dragging)return;const {side,x,y,origin,canvas}=dragging;state.pan[side]={x:origin.x+event.clientX-x,y:origin.y+event.clientY-y};canvas.firstElementChild.style.transform=`translate(${state.pan[side].x}px,${state.pan[side].y}px) scale(${state.zoom[side]})`;});
document.addEventListener('pointerup',()=>dragging=null);
document.addEventListener('pointercancel',()=>dragging=null);
resetSources();render();
