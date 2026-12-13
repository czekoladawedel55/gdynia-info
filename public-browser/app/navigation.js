/* Address bar and safe top-level navigation, shared by desktop releases. */
(function(root){
function safe(value){try{const u=new URL(value);return ['http:','https:'].includes(u.protocol)&&!!u.hostname&&!u.username&&!u.password}catch{return false}}
function address(value,search){const q=String(value||'').trim();if(!q)return null;if(safe(q))return new URL(q).href;if(/^(?:https?|file|javascript|data|about|chrome|blob|ftp):/i.test(q))return null;if(!/\s/.test(q)){const candidate=q.startsWith('//')?'https:'+q:'https://'+q;try{const u=new URL(candidate);if(safe(candidate)&&(u.hostname.includes('.')||u.hostname==='localhost'||u.hostname.startsWith('[')))return u.href}catch{}}return search(q)}
function eventURL(e,u){return typeof u==='string'?u:typeof u?.url==='string'?u.url:typeof e?.url==='string'?e.url:''}
const api={safe,address,eventURL};if(typeof module!=='undefined'&&module.exports)module.exports=api;else root.Navigation=api;
})(globalThis);
