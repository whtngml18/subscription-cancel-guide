const groups = ['전체', '영상·OTT', '음악·오디오', '쇼핑·멤버십', '배달·생활', '도서·교육', 'AI·업무', '클라우드·저장', '게임'];
const symbols = ['◈','▷','♫','▣','⌂','▤','✦','☁','◇'];
const colors = ['','#fae9ee','#daf6ed','#fbefd9','#e8f2ff','#f8ecd9','#eee7fa','#e5eff8','#ede8f7'];
const records = [
  ['넷플릭스','Netflix',1,'netflix.com','NETFLIX',13500,1,'N'],
  ['디즈니+','Disney+',1,'disneyplus.com','Disney Plus',9900,2,'D+'],
  ['왓챠','WATCHA',1,'watcha.com','왓챠',7900,2,'W'],
  ['웨이브','Wavve',1,'wavve.com','콘텐츠웨이브',7900,2,'웨'],
  ['유튜브 프리미엄','YouTube Premium',1,'youtube.com','youtube premium',14900,2,'▶'],
  ['쿠팡플레이','Coupang Play',1,'coupangplay.com','쿠팡플레이',null,2,'CP'],
  ['티빙','TVING',1,'tving.com','CJ ENM',13500,2,'T'],
  ['멜론','Melon',2,'melon.com','카카오엔터테인먼트|카카오엔터',10900,2,'M'],
  ['스포티파이','Spotify',2,'spotify.com','SPOTIFY',11990,1,'S'],
  ['애플 뮤직','Apple Music',2,'music.apple.com','apple.com/bill|애플',8900,1,'♪'],
  ['지니뮤직','Genie Music',2,'genie.co.kr','지니뮤직',8400,2,'G'],
  ['플로','FLO',2,'music-flo.com','드림어스컴퍼니',7900,2,'F'],
  ['네이버플러스 멤버십','Naver Plus',3,'naver.com','네이버페이|네이버 플러스',4900,2,'N+'],
  ['쿠팡 와우','Coupang Wow',3,'coupang.com','쿠팡|와우 멤버십',7890,2,'C'],
  ['컬리멤버스','Kurly Members',3,'kurly.com','마켓컬리',1900,2,'K'],
  ['배민클럽','Baemin Club',4,'baemin.com','우아한형제들|배달의민족',3990,2,'배'],
  ['요기패스X','Yogiyo',4,'yogiyo.co.kr','위대한상상|요기요',2900,2,'요'],
  ['밀리의 서재','Millie',5,'millie.co.kr','밀리의서재',11900,2,'밀'],
  ['리디셀렉트','RIDI Select',5,'ridibooks.com','리디',4900,1,'R'],
  ['챗GPT 플러스','ChatGPT Plus',6,'chatgpt.com','OpenAI|Chat GPT',null,2,'AI'],
  ['노션 플러스','Notion Plus',6,'notion.so','NOTION LABS|notion.com',13000,2,'N'],
  ['어도비 크리에이티브 클라우드','Adobe Creative Cloud',6,'adobe.com','ADOBE',null,3,'A'],
  ['구글 원','Google One',7,'one.google.com','Google One|play.google.com',2400,1,'G'],
  ['아이클라우드+','iCloud+',7,'icloud.com','apple.com/bill|애플',1100,1,'iC'],
  ['닌텐도 스위치 온라인','Nintendo Switch Online',8,'nintendo.co.kr','한국닌텐도',1660,2,'N'],
  ['플레이스테이션 플러스','PlayStation Plus',8,'playstation.com','Sony|PS Plus',7500,2,'PS']
];
const catalog = records.map(([name,latin,group,domain,aliases,amount,level,initial],id)=>({id,name,latin,group,domain,aliases,amount,level,initial}));
const app=document.querySelector('#app');
const query=document.querySelector('#query');
const search=document.querySelector('#search-form');
const levelNames=['','쉬움','보통','어려움'];
let category=0;
let sort='name';
let returnFocus=false;
const won=n=>new Intl.NumberFormat('ko-KR').format(n)+'원';
const normalize=s=>s.normalize('NFKC').toLowerCase().replace(/^https?:\/\/|^www\./g,'').replace(/[\s_·-]+/g,'');
function find(raw) {
  const term=normalize(raw.trim());
  if(!term) return catalog;
  const domain=term.split(/[/?#]/)[0];
  return catalog.filter(s=>[s.name,s.latin,s.domain,...s.aliases.split('|')].some(value=>{
    const normalized=normalize(value);
    return normalized.includes(term) || (domain.includes('.') && (normalized===domain || domain.endsWith('.'+normalized)) && (!normalized.includes('/') || normalized===term));
  }));
}
function badge(s){return '<span class="badge" aria-hidden="true" style="--badge:'+colors[s.group]+'">'+s.initial+'</span>'}
function tile(s){return '<a class="tile" href="#service/'+s.id+'"><div class="tile-top">'+badge(s)+'<div><h3>'+s.name+'</h3><small>'+s.latin+'</small></div></div><div class="meta"><span>'+groups[s.group]+'</span><b>'+(s.amount===null?'요금 확인 필요':'월 '+won(s.amount))+'</b></div><div class="tile-bottom"><span class="dot" data-level="'+s.level+'">해지 '+levelNames[s.level]+'</span><span aria-hidden="true">↗</span></div></a>'}
function sorted(items){
  return [...items].sort((a,b)=>{
    const alpha=a.name.localeCompare(b.name,'ko');
    if(sort==='easy'||sort==='hard') return (sort==='easy'?a.level-b.level:b.level-a.level)||alpha;
    if(sort==='low'||sort==='high') {
      if(a.amount===null||b.amount===null) return Number(a.amount===null)-Number(b.amount===null)||alpha;
      return (sort==='low'?a.amount-b.amount:b.amount-a.amount)||alpha;
    }
    return alpha;
  });
}
function refresh(){
  const term=query.value.trim();
  const entries=term?find(term):catalog.filter(s=>category===0||s.group===category);
  document.querySelector('#result-title').textContent=term?'전체 서비스 검색 결과':category===0?'전체 서비스':groups[category];
  document.querySelector('#count').textContent=entries.length+'개 서비스 · 예시 데이터';
  document.querySelector('#cards').innerHTML=entries.length?sorted(entries).map(tile).join(''):'<div class="empty"><h3>검색 결과가 없어요</h3><p>서비스명이나 결제 사이트 주소를 확인해 주세요.</p><a class="back" href="#request">서비스 추가 요청 ↗</a></div>';
  const popular=[0,7,6,12,14,17].map(index=>catalog[index]).filter(s=>category===0||s.group===category);
  const shortcuts=popular.length?popular:entries.slice(0,4);
  document.querySelector('#popular').hidden=Boolean(term)||!shortcuts.length;
  document.querySelector('#popular').innerHTML='<b>자주 찾는 서비스</b>'+shortcuts.map(s=>'<a class="chip" href="#service/'+s.id+'">'+s.name+'</a>').join('');
  app.querySelectorAll('[data-category]').forEach(b=>b.setAttribute('aria-pressed',String(!term&&Number(b.dataset.category)===category)));
  search.querySelector('button').hidden=!query.value;
}
function browse(){
  app.replaceChildren(document.querySelector('#directory').content.cloneNode(true));
  document.querySelector('#categories').innerHTML=groups.map((name,index)=>'<button data-category="'+index+'"><span aria-hidden="true">'+symbols[index]+'</span>'+name+'<small>'+(index?catalog.filter(s=>s.group===index).length:catalog.length)+'</small></button>').join('');
  document.querySelector('#categories').onclick=e=>{
    const button=e.target.closest('[data-category]');
    if(!button)return;
    query.value='';
    category=Number(button.dataset.category);
    refresh();
  };
  const order=document.querySelector('#order');
  order.value=sort;
  order.onchange=()=>{sort=order.value;refresh()};
  refresh();
}
const stores={
  apple:{name:'Apple App Store',cancel:'https://support.apple.com/ko-kr/118428',refund:'https://reportaproblem.apple.com/',stop:'설정 → Apple 계정 → 구독에서 해당 서비스의 갱신을 취소하세요.',ask:'Apple의 문제 신고 페이지에서 결제 항목을 선택해 환불을 요청하세요.'},
  google:{name:'Google Play',cancel:'https://play.google.com/store/account/subscriptions',refund:'https://support.google.com/googleplay/answer/2479637?hl=ko',stop:'Play 스토어의 결제 및 정기 결제 메뉴에서 구독 상태를 확인하세요.',ask:'Google Play 환불 도움말에서 결제 항목의 신청 경로를 확인하세요.'}
};
function detailPanel(s,refund){
  const direct={name:'공식 웹사이트',cancel:s.id===0?'https://www.netflix.com/cancelplan':'https://'+s.domain,refund:'https://'+s.domain,stop:s.id===7?'내 정보 → 이용권 관리 → 해지 신청 경로를 확인하세요.':'계정의 구독 또는 멤버십 관리에서 갱신 상태를 확인하세요.',ask:'결제 내역을 확인하고 해당 서비스 고객센터에 환불 가능 여부를 문의하세요.'};
  const rows=[direct,stores.apple,stores.google];
  return '<p class="muted">결제 내역과 일치하는 경로를 확인하세요. 앱 마켓 행은 해당 마켓으로 결제한 경우에 적용됩니다.</p>'+rows.map(r=>'<div class="route"><h3>'+r.name+'</h3><div>'+(refund?r.ask:r.stop)+'<small>'+(refund?'환불 조건은 구매 내역과 이용 상태에 따라 달라질 수 있어요.':'해지나 갱신 중단이 완료됐는지 결제처에서 확인하세요.')+'</small></div><a href="'+(refund?r.refund:r.cancel)+'" target="_blank" rel="noopener">공식 페이지 ↗</a></div>').join('')+'<p class="muted">안내 문구는 화면 검토용이며 최종 확인일은 검증 후 표시됩니다.</p>';
}
function details(s){
  app.innerHTML='<section class="detail"><a class="back" href="#browse">← 서비스 찾기</a><div class="detail-title">'+badge(s)+'<div><h1>'+s.name+'</h1><p class="muted">'+s.latin+' · '+groups[s.group]+(s.amount===null?'':' · 월 '+won(s.amount)+' 예시')+'</p></div><a class="btn" href="#my">내 구독에 추가</a></div><section class="box billing"><h2>결제처 정보</h2><p>영수증에 표시된 사이트 주소와 결제처를 비교해 보세요.</p><div class="pills"><span class="chip">'+s.domain+'</span><span class="chip">'+s.aliases.split('|')[0]+'</span></div></section><div class="tabs" role="tablist" aria-label="안내 종류"><button id="tab-stop" type="button" role="tab">해지 방법</button><button id="tab-refund" type="button" role="tab">환불 방법</button></div><div id="guide-panel" role="tabpanel"></div><div class="tab-foot"><button type="button" id="swap"></button></div></section>';
  app.querySelector('.detail-title .btn').href = '#my/' + s.id;
  const tabs=[document.querySelector('#tab-stop'),document.querySelector('#tab-refund')];
  const panel=document.querySelector('#guide-panel');
  const swap=document.querySelector('#swap');
  function selectTab(index,focus=false){
    tabs.forEach((tab,i)=>{tab.setAttribute('aria-selected',String(i===index));tab.tabIndex=i===index?0:-1});
    panel.setAttribute('aria-labelledby',tabs[index].id);
    panel.innerHTML=detailPanel(s,index===1);
    swap.textContent=index===1?'해지 방법도 확인하기 →':'환불 방법도 확인하기 →';
    swap.onclick=()=>selectTab(1-index,true);
    if(focus)tabs[index].focus();
  }
  tabs.forEach((tab,i)=>{
    tab.onclick=()=>selectTab(i);
    tab.onkeydown=e=>{if(['ArrowLeft','ArrowRight','Home','End'].includes(e.key)){e.preventDefault();selectTab(e.key==='Home'?0:e.key==='End'?1:1-i,true)}};
  });
  selectTab(0);
}
function home(){
  app.innerHTML='<section class="hero"><div class="wrap"><div><h1>구독 해지 방법을<br>한곳에서 찾으세요</h1><p>서비스명이나 결제 사이트 주소로 찾고, 다음 결제 전에 정리하세요.</p><form id="demo-form" class="search"><span aria-hidden="true">⌕</span><input id="demo-query" aria-label="검색 체험" placeholder="멜론 또는 melon.com으로 검색해 보세요"></form><div class="demo-options" id="demo-options"></div></div><section class="panel"><h2>내 구독 미리보기</h2><p class="muted">월 구독료와 결제 예정일</p><div id="demo-panel"></div></section></div></section><section class="wrap home-body"><div id="landing-result" class="landing-result"></div><h2>가입 전에도, 결제 후에도 확인하세요</h2><div class="features"><section class="box"><h3>내 구독</h3><b>다음 결제 12월 8일</b><p>결제일을 등록하고, 결제 전에 받을 알림을 설정해요.</p></section><section class="box"><h3>가입 전 구독료 계산</h3><b>월 18,800원</b><p>서비스와 요금제를 골라 월 환산액을 확인해요.</p></section></div><a class="btn" href="#browse">서비스 사용해보기 →</a></section>';
  const field=document.querySelector('#demo-query');
  const options=document.querySelector('#demo-options');
  function showDemo(s){
    const result=document.querySelector('#landing-result');
    result.innerHTML='<section class="box"><h2>'+s.name+' · 해지·환불 안내 체험</h2><div class="tabs"><button type="button">해지 방법</button><button type="button">환불 방법</button></div><div class="landing-guide"></div><p><a class="back" href="#service/'+s.id+'">서비스 상세 보기 →</a></p></section>';
    const buttons=[...result.querySelectorAll('.tabs button')];
    function showGuide(index){
      buttons.forEach((button,i)=>button.setAttribute('aria-pressed',String(i===index)));
      result.querySelector('.landing-guide').innerHTML=detailPanel(s,index===1);
    }
    buttons.forEach((button,index)=>button.onclick=()=>showGuide(index));
    showGuide(0);
    result.scrollIntoView({behavior:matchMedia('(prefers-reduced-motion: reduce)').matches?'instant':'smooth'});
  }
  function suggestions(){
    const entries=field.value.trim()?find(field.value).slice(0,5):[catalog[7],catalog[0],catalog[6]];
    options.innerHTML=entries.length?entries.map(s=>'<button class="chip" type="button" data-service="'+s.id+'">'+s.name+'</button>').join(''):'<small>검색 결과가 없어요.</small>';
    return entries;
  }
  document.querySelector('#demo-form').onsubmit=e=>{e.preventDefault();const [first]=suggestions();if(first)showDemo(first)};
  field.oninput=suggestions;
  options.onclick=e=>{const b=e.target.closest('[data-service]');if(b)showDemo(catalog[b.dataset.service])};
  suggestions();
  updateDemo();
}
const demoViews=[
  '<div class="demo-row">월 구독료 합계 <small>'+won(18800)+'</small></div><div class="demo-row">'+badge(catalog[7])+'멜론 <small>12월 8일 · '+won(10900)+'</small></div><div class="demo-row">'+badge(catalog[3])+'웨이브 <small>12월 15일 · '+won(7900)+'</small></div>',
  '<div class="demo-row">다음 결제 예정 <small>12월 8일</small></div><div class="demo-row">'+badge(catalog[7])+'멜론 <small>결제 3일 전 이메일 알림</small></div><div class="demo-row">'+badge(catalog[3])+'웨이브 <small>결제 알림 꺼짐</small></div>'
];
let demoIndex=0;
function updateDemo(){const panel=document.querySelector('#demo-panel');if(panel)panel.innerHTML=demoViews[demoIndex]}
setInterval(()=>{if(!matchMedia('(prefers-reduced-motion: reduce)').matches){demoIndex=(demoIndex+1)%demoViews.length;updateDemo()}},4600);
function auxiliary(route){
  const pages={
    billing:['결제 사이트 주소로 찾기','영수증이나 결제 알림에서 사이트 주소를 복사해 위 검색창에 붙여넣으세요. 앱 마켓처럼 여러 서비스가 같은 결제처를 쓰는 경우 검색 결과에서 후보 서비스를 비교하세요.'],
    request:['서비스 추가 요청','추가할 서비스와 공식 주소를 남기는 화면입니다. 이 미리보기에서는 요청이 접수되지 않습니다.'],
    calc:['구독료 계산','관심 있는 서비스를 선택하면 예시 월 합계를 확인할 수 있어요.'],
    login:['로그인','내 구독과 알림 설정을 저장하려면 로그인이 필요해요. 실제 계정 연동은 이 시안에서 제공하지 않습니다.']
  };
  const [title,desc]=pages[route];
  app.innerHTML='<section class="simple"><a class="back" href="#browse">← 서비스 찾기</a><h1>'+title+'</h1><p class="muted">'+desc+'</p><div id="aux-body" class="box"></div></section>';
  const body=document.querySelector('#aux-body');
  if(route==='calc'){
    body.innerHTML='<h2 id="total">월 합계 0원</h2><table><thead><tr><th>서비스</th><th>예시 월 요금</th></tr></thead><tbody>'+catalog.filter(s=>s.amount!==null).map(s=>'<tr><td><label><input type="checkbox" value="'+s.amount+'"> '+s.name+'</label></td><td>'+won(s.amount)+'</td></tr>').join('')+'</tbody></table>';
    body.onchange=()=>{document.querySelector('#total').textContent='월 합계 '+won([...body.querySelectorAll('input:checked')].reduce((sum,input)=>sum+Number(input.value),0))};
  }else if(route==='billing'){body.innerHTML='<button id="address-example" class="btn" type="button">melon.com 검색해 보기</button>';document.querySelector('#address-example').onclick=()=>{query.value='https://www.melon.com/';searchNow()}}
  else{body.hidden=true}
}
function render(){
  const [route,id]=location.hash.slice(1).split('/');
  search.querySelector('button').hidden=!query.value;
  if(route==='browse')browse();
  else if(route==='service'&&catalog[id])details(catalog[id]);
  else if(route==='my'){
    const budgetPage = new URL('my-subscriptions-preview.html', location.href);
    if (catalog[id]) budgetPage.searchParams.set('service', catalog[id].domain);
    location.replace(budgetPage);
    return;
  }
  else if(['billing','request','calc','login'].includes(route))auxiliary(route);
  else{
    query.value='';
    search.querySelector('button').hidden=true;
    home();
  }
  if(returnFocus){query.focus();returnFocus=false}
  window.scrollTo(0,0);
}
function searchNow(){
  if(location.hash==='#browse')refresh();
  else{ returnFocus=true;location.hash='browse' }
}
search.onsubmit=e=>{e.preventDefault();searchNow()};
search.onreset=e=>{e.preventDefault();query.value='';searchNow();query.focus()};
query.oninput=searchNow;
document.addEventListener('keydown',e=>{
  if(e.key==='/'&&!e.ctrlKey&&!e.metaKey&&!e.altKey&&!e.target.matches('input,textarea,select,[contenteditable]')){e.preventDefault();query.focus()}
});
window.addEventListener('hashchange',render);
render();
