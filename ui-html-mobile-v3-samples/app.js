function toast(msg){
  const t=document.getElementById('toast');
  if(!t) return;
  t.textContent=msg;
  t.classList.add('show');
  setTimeout(()=>t.classList.remove('show'), 1600);
}
function setActiveBottom(){
  const file=(location.pathname.split('/').pop()||'chat.html');
  document.querySelectorAll('[data-nav]').forEach(a=>{
    if(a.getAttribute('href')===file) a.classList.add('active');
  });
}
function openModal(src, cap){
  const m=document.getElementById('modal');
  const img=document.getElementById('modalImg');
  const c=document.getElementById('modalCap');
  if(!m||!img) return;
  img.src=src;
  if(c) c.textContent=cap||'보기';
  m.classList.add('open');
}
function closeModal(){
  const m=document.getElementById('modal');
  if(m) m.classList.remove('open');
}
document.addEventListener('DOMContentLoaded', ()=>{
  setActiveBottom();
  document.querySelectorAll('[data-toast]').forEach(el=>{
    el.addEventListener('click', ()=>toast(el.getAttribute('data-toast')||'완료'));
  });
  document.querySelectorAll('[data-open]').forEach(el=>{
    el.addEventListener('click', ()=>{
      openModal(el.getAttribute('data-src')||'', el.getAttribute('data-cap')||'');
    });
  });
  const m=document.getElementById('modal');
  if(m) m.addEventListener('click',(e)=>{ if(e.target===m) closeModal(); });
});