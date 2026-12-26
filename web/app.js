{
const $=i=>document.getElementById(i);
const qs=new URLSearchParams(location.search).get('lang');
let lang=(()=>{try{const v=qs||localStorage.getItem('revela-lang');if(v==='en'||v==='es')return v}catch(e){}return /^es\b/i.test(navigator.language||'')?'es':'en'})();
const t=k=>I18N[lang][k]??I18N.en[k]??k;
const calm=matchMedia('(prefers-reduced-motion:reduce)').matches;

// Botones de opción única
const chips=(box,keys,pre,cur,on)=>{box.innerHTML=keys.map(k=>`<button type="button" data-k="${k}" data-i18n="${pre}${k}" aria-pressed="${k===cur}"></button>`).join('');
box.onclick=e=>{const b=e.target.closest('button');if(!b)return;for(const x of box.children)x.setAttribute('aria-pressed',x===b);on(b.dataset.k)}};

// Portada: 13 fotogramas reales del motor, de 0 a 1,2 EV, fundidos entre sí
const dev=$('dev'),ev=$('ev'),N=13;let v=0,ready=false,touched=false;
const fr=[dev.querySelector('img')];
for(let i=1;i<N;i++){const m=new Image();m.src=`img/expo_${i}.webp`;m.alt='';m.style.opacity=0;dev.insertBefore(m,$('tip'));fr.push(m)}
const show=x=>{v=Math.min(N-1,Math.max(0,x));const a=Math.min(N-2,Math.floor(v));if(ready)fr.forEach((m,i)=>{m.style.opacity=i===a?1:i===a+1?v-a:0});ev.value=v;const s=(v/10).toFixed(1);$('evo').textContent=(lang==='es'?s.replace('.',','):s)+' EV'};
const stop=()=>{touched=true;$('tip').style.opacity=0};
Promise.all(fr.map(m=>m.decode().catch(()=>{}))).then(()=>{ready=true;if(touched||calm){if(!touched)v=11;show(v);return}
const t0=performance.now()+500;const step=n=>{if(touched)return;const k=Math.min(1,Math.max(0,(n-t0)/2200)),e=k<.5?2*k*k:1-(2-2*k)**2/2;show(11*e);$('tip').style.opacity=k>0&&k<1?1:0;$('tip').style.left=22+56*e+'%';if(k<1)requestAnimationFrame(step)};requestAnimationFrame(step)});
let from=null;
dev.onpointerdown=e=>{stop();from=[e.clientX,v];dev.setPointerCapture(e.pointerId)};
dev.onpointermove=e=>{if(from)show(from[1]+(e.clientX-from[0])/dev.clientWidth*N)};
dev.onpointerup=dev.onpointercancel=()=>{from=null};dev.ondragstart=e=>e.preventDefault();
ev.oninput=()=>{stop();show(+ev.value)};

// Herramientas
let tool='drama';const cmp=$('cmp');
const paint=()=>{$('tpic').src=`img/t_${cmp.getAttribute('aria-pressed')==='true'?'none':tool}.webp`};
chips($('tools'),['curves','details','tonal','hdr','drama','glow','vintage','film','retrolux','grunge','bnw','noir','selective','blur','vignette'],'t_',tool,k=>{tool=k;cmp.setAttribute('aria-pressed','false');paint()});
cmp.onclick=()=>{cmp.setAttribute('aria-pressed',cmp.getAttribute('aria-pressed')!=='true');paint()};

// Estilos y su código
let look='morning';
const drawQr=()=>{const [n,h]=QR[look+'_'+lang];const b=[...h].map(c=>parseInt(c,16).toString(2).padStart(4,'0')).join('').replace(/^0*1/,'');let d='';for(let i=0;i<n*n;i++)if(b[i]==='1')d+=`M${i%n+4} ${Math.floor(i/n)+4}h1v1h-1z`;
$('qr').setAttribute('viewBox',`0 0 ${n+8} ${n+8}`);$('qr').innerHTML=`<path fill="#1e130d" shape-rendering="crispEdges" d="${d}"/>`};
chips($('lk'),['calido','frio','vibrante','morning','pelicula','byn'],'k_',look,k=>{look=k;$('la').src=`img/lf_${k}.webp`;$('lb').src=`img/lb_${k}.webp`;drawQr()});

// Capas: la suma de las activas elige una de las ocho combinaciones
$('lay').onchange=()=>{const m=[...$('lay').querySelectorAll('input:checked')].reduce((a,i)=>a+ +i.value,0);$('cap').src=`img/capa_${m}.webp`;$('ot').hidden=m!==0};

// Idioma
const apply=()=>{document.documentElement.lang=lang;document.title=t('meta_title');document.querySelector('meta[name=description]').content=t('meta_desc');
for(const e of document.querySelectorAll('[data-i18n]'))e.textContent=t(e.dataset.i18n);
for(const e of document.querySelectorAll('[data-i18n-aria]'))e.setAttribute('aria-label',t(e.dataset.i18nAria));
for(const e of document.querySelectorAll('[data-i18n-alt]'))e.alt=t(e.dataset.i18nAlt);
const b=$('lang');b.textContent=t('lang_btn');b.setAttribute('aria-label',t('lang_aria'));b.lang=lang==='es'?'en':'es';
const w=document.querySelector('video');if(w.getAttribute('src')!==t('video_src')){w.poster=t('poster');w.src=t('video_src')}
drawQr();show(v)};
$('lang').onclick=()=>{lang=lang==='es'?'en':'es';try{localStorage.setItem('revela-lang',lang)}catch(e){}
// La URL lleva el idioma para poder compartir la versión en castellano
const u=new URL(location.href);if(lang==='es')u.searchParams.set('lang','es');else u.searchParams.delete('lang');history.replaceState(null,'',u);apply()};
apply();
}
