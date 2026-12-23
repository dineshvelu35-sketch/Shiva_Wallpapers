// Sivam wallpapers API + admin upload page.
// Bindings: DB (D1 sivam-walls), IMAGES (Workers KV sivam-images), secret ADMIN_KEY.
// Images live in KV, not R2: KV is in the free plan and can never bill (over a limit it just errors).
//
// Public:
//   GET  /api/walls              live wallpapers, newest first
//   GET  /img/thumb/<id>.jpg     360px wide thumbnail
//   GET  /img/full/<id>.jpg      full image (long side <= 2560)
// Admin (header X-Admin-Key):
//   GET  /admin                  upload page (single or bulk)
//   GET  /admin/api/list         everything, hidden ones too
//   POST /admin/api/upload       multipart: full, thumb, title, category, w, h
//   POST /admin/api/toggle       {id}  show / hide
//   POST /admin/api/delete       {id}

const CATEGORIES = ["shiva", "lingam", "nataraja", "temple", "kailash", "quotes"];

export default {
  async fetch(req, env) {
    const url = new URL(req.url);
    const p = url.pathname;
    try {
      if (req.method === "GET" && p === "/api/walls") return walls(env);
      if (req.method === "GET" && p.startsWith("/img/")) return image(env, p);
      if (req.method === "GET" && (p === "/admin" || p === "/admin/")) return html(ADMIN_PAGE);
      if (p.startsWith("/admin/api/")) {
        if (!authed(req, env)) return json({ error: "wrong key" }, 401);
        if (req.method === "GET" && p === "/admin/api/list") return list(env);
        if (req.method === "POST" && p === "/admin/api/upload") return upload(req, env);
        if (req.method === "POST" && p === "/admin/api/toggle") return toggle(req, env);
        if (req.method === "POST" && p === "/admin/api/delete") return remove(req, env);
      }
      if (p === "/") return new Response("Sivam API", { headers: { "content-type": "text/plain" } });
      return json({ error: "not found" }, 404);
    } catch (e) {
      return json({ error: String(e && e.message || e) }, 500);
    }
  },
};

function json(o, status = 200, extra = {}) {
  return new Response(JSON.stringify(o), { status, headers: { "content-type": "application/json; charset=utf-8", ...extra } });
}
function html(s) {
  return new Response(s, { headers: { "content-type": "text/html; charset=utf-8", "cache-control": "no-store" } });
}

function authed(req, env) {
  const got = req.headers.get("x-admin-key") || "";
  const want = env.ADMIN_KEY || "";
  if (!want || got.length !== want.length) return false;
  let diff = 0;
  for (let i = 0; i < want.length; i++) diff |= got.charCodeAt(i) ^ want.charCodeAt(i);
  return diff === 0;
}

async function walls(env) {
  const { results } = await env.DB.prepare(
    "SELECT id, title, category, w, h, created_at FROM walls WHERE live = 1 ORDER BY created_at DESC LIMIT 1000"
  ).all();
  return json({ walls: results, now: Date.now() }, 200, { "cache-control": "public, max-age=300" });
}

async function image(env, p) {
  const m = p.match(/^\/img\/(thumb|full)\/([a-z0-9]{6,32})\.jpg$/);
  if (!m) return json({ error: "bad path" }, 404);
  // cacheTtl keeps hot images at the edge so KV reads stay low
  const body = await env.IMAGES.get(`${m[1]}/${m[2]}.jpg`, { type: "arrayBuffer", cacheTtl: 86400 });
  if (!body) return json({ error: "not found" }, 404);
  return new Response(body, {
    headers: { "content-type": "image/jpeg", "cache-control": "public, max-age=31536000, immutable" },
  });
}

async function list(env) {
  const { results } = await env.DB.prepare("SELECT * FROM walls ORDER BY created_at DESC LIMIT 2000").all();
  return json({ walls: results });
}

function newId() {
  const t = Date.now().toString(36);
  const r = Array.from(crypto.getRandomValues(new Uint8Array(5)), (b) => (b % 36).toString(36)).join("");
  return t + r;
}

async function upload(req, env) {
  const form = await req.formData();
  const full = form.get("full");
  const thumb = form.get("thumb");
  if (!(full instanceof File) || !(thumb instanceof File)) return json({ error: "full and thumb files are required" }, 400);
  if (full.size > 6 * 1024 * 1024) return json({ error: "image over 6 MB after resizing" }, 400);
  const w = parseInt(form.get("w"), 10), h = parseInt(form.get("h"), 10);
  if (!(w > 0 && h > 0)) return json({ error: "missing size" }, 400);
  let category = String(form.get("category") || "shiva");
  if (!CATEGORIES.includes(category)) category = "shiva";
  const title = String(form.get("title") || "").slice(0, 80);
  const id = newId();
  await env.IMAGES.put(`full/${id}.jpg`, await full.arrayBuffer());
  await env.IMAGES.put(`thumb/${id}.jpg`, await thumb.arrayBuffer());
  await env.DB.prepare("INSERT INTO walls (id, title, category, w, h, bytes, created_at, live) VALUES (?, ?, ?, ?, ?, ?, ?, 1)")
    .bind(id, title, category, w, h, full.size, Date.now()).run();
  return json({ ok: true, id });
}

async function toggle(req, env) {
  const { id } = await req.json();
  await env.DB.prepare("UPDATE walls SET live = 1 - live WHERE id = ?").bind(String(id)).run();
  return json({ ok: true });
}

async function remove(req, env) {
  const { id } = await req.json();
  const sid = String(id);
  await env.IMAGES.delete(`full/${sid}.jpg`);
  await env.IMAGES.delete(`thumb/${sid}.jpg`);
  await env.DB.prepare("DELETE FROM walls WHERE id = ?").bind(sid).run();
  return json({ ok: true });
}

const ADMIN_PAGE = `<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Sivam admin</title>
<style>
:root{--paper:#F3E3C3;--ink:#2B1D14;--red:#C8341E;--muted:#6B5A48;--rule:#D9C3A0;--leaf:#1F6B3F}
*{box-sizing:border-box}
body{margin:0;background:var(--paper);color:var(--ink);font:16px/1.45 Georgia,"Noto Serif Tamil",serif}
header{border-bottom:4px solid var(--red);padding:18px 22px 12px;display:flex;align-items:baseline;gap:14px;flex-wrap:wrap}
h1{margin:0;font-size:28px;color:var(--red)}
header small{color:var(--muted)}
main{max-width:1100px;margin:0 auto;padding:18px 22px 60px}
h2{font-size:20px;margin:28px 0 10px;border-bottom:1px solid var(--rule);padding-bottom:6px}
button,select,input{font:inherit;color:var(--ink)}
button{background:var(--paper);border:2px solid var(--ink);border-radius:6px;padding:8px 14px;cursor:pointer}
button.go{background:var(--red);border-color:#9E2614;color:var(--paper);font-weight:bold}
button:disabled{opacity:.5;cursor:default}
select,input[type=text],input[type=password]{border:1.5px solid var(--ink);border-radius:4px;padding:7px 9px;background:#FBF1DC}
#drop{border:2px dashed var(--ink);border-radius:8px;padding:34px 18px;text-align:center;background:#FBF1DC;cursor:pointer}
#drop.over{background:#F7D9C8;border-color:var(--red)}
#drop b{font-size:20px}
.row{display:flex;gap:10px;align-items:center;flex-wrap:wrap;margin:12px 0}
.queue{display:grid;grid-template-columns:repeat(auto-fill,minmax(170px,1fr));gap:12px}
.item{border:1px solid var(--ink);border-radius:6px;background:#FBF1DC;overflow:hidden}
.item img{width:100%;aspect-ratio:9/16;object-fit:cover;display:block;background:var(--rule)}
.item .f{padding:8px;display:flex;flex-direction:column;gap:6px}
.item .f input,.item .f select{width:100%;padding:5px 7px;font-size:14px}
.st{font-size:13px;color:var(--muted)}
.st.ok{color:var(--leaf)} .st.err{color:var(--red)}
.item.hidden img{opacity:.35}
.lib .act{display:flex;gap:6px} .lib .act button{padding:4px 8px;font-size:13px;flex:1}
#login{max-width:420px;margin:70px auto;padding:0 22px}
.bar{height:6px;background:var(--rule);border-radius:3px;overflow:hidden;flex:1;min-width:160px}
.bar i{display:block;height:100%;width:0;background:var(--red)}
</style></head><body>
<div id="login" hidden>
  <h1>Sivam admin</h1>
  <p>Enter the admin key.</p>
  <div class="row"><input id="key" type="password" style="flex:1"><button class="go" id="enter">Open</button></div>
  <p class="st err" id="loginErr"></p>
</div>
<div id="app" hidden>
<header><h1>Sivam admin</h1><small id="count"></small><span style="flex:1"></span><button id="logout">Lock</button></header>
<main>
  <h2>Upload</h2>
  <div id="drop"><b>Drop one photo or a whole batch here</b><br><span class="st">or tap to pick. Portrait JPG/PNG/WebP, at least 720 x 1280. Big ones are resized to 2560 px.</span>
    <input id="files" type="file" accept="image/*" multiple hidden></div>
  <div class="row">
    <label>Category for new photos <select id="defCat"></select></label>
    <label><input type="checkbox" id="nameTitle" checked> Use file name as title</label>
  </div>
  <div class="row"><button class="go" id="upAll" disabled>Upload all</button><button id="clear" disabled>Clear list</button>
    <div class="bar"><i id="prog"></i></div><span class="st" id="progTxt"></span></div>
  <div class="queue" id="queue"></div>

  <h2>Live in the app</h2>
  <p class="st">Hide takes it out of the app (phones pick it up within a few hours). Delete removes it for good.</p>
  <div class="queue lib" id="lib"></div>
</main></div>
<script>
const CATS=[["shiva","Shiva"],["lingam","Lingam"],["nataraja","Nataraja"],["temple","Temple"],["kailash","Kailash"],["quotes","Quotes"]];
const $=s=>document.querySelector(s);
let KEY=localStorage.getItem("sivamKey")||"";
let queue=[];
function opts(sel){return CATS.map(([v,l])=>'<option value="'+v+'"'+(v===sel?' selected':'')+'>'+l+'</option>').join("")}
$("#defCat").innerHTML=opts("shiva");

async function api(path,opt={}){opt.headers=Object.assign({"x-admin-key":KEY},opt.headers||{});
  const r=await fetch(path,opt);const j=await r.json().catch(()=>({error:"bad reply"}));
  if(r.status===401){showLogin("Wrong key");throw new Error("auth")}
  if(!r.ok)throw new Error(j.error||r.status);return j}
function showLogin(err){$("#app").hidden=true;$("#login").hidden=false;$("#loginErr").textContent=err||""}
async function start(){if(!KEY)return showLogin();try{await loadLib();$("#login").hidden=true;$("#app").hidden=false}catch(e){if(e.message!=="auth")showLogin(e.message)}}
$("#enter").onclick=()=>{KEY=$("#key").value.trim();localStorage.setItem("sivamKey",KEY);start()};
$("#key").onkeydown=e=>{if(e.key==="Enter")$("#enter").click()};
$("#logout").onclick=()=>{localStorage.removeItem("sivamKey");KEY="";showLogin()};

const drop=$("#drop");
drop.onclick=()=>$("#files").click();
$("#files").onchange=e=>{add([...e.target.files]);e.target.value=""};
drop.ondragover=e=>{e.preventDefault();drop.classList.add("over")};
drop.ondragleave=()=>drop.classList.remove("over");
drop.ondrop=e=>{e.preventDefault();drop.classList.remove("over");add([...e.dataTransfer.files].filter(f=>f.type.startsWith("image/")))};

function titleFrom(name){return $("#nameTitle").checked?name.replace(/\\.[^.]+$/,"").replace(/[_-]+/g," ").trim().slice(0,80):""}
function add(files){
  for(const f of files){
    const it={file:f,url:URL.createObjectURL(f),cat:$("#defCat").value,title:titleFrom(f.name),state:"ready",msg:"Ready"};
    queue.push(it);
  }
  drawQueue();
}
function drawQueue(){
  const q=$("#queue");q.innerHTML="";
  queue.forEach((it,i)=>{
    const d=document.createElement("div");d.className="item";
    d.innerHTML='<img src="'+it.url+'"><div class="f"><input type="text" placeholder="Title (optional)"><select>'+opts(it.cat)+'</select><span class="st"></span></div>';
    const [inp,sel,st]=[d.querySelector("input"),d.querySelector("select"),d.querySelector(".st")];
    inp.value=it.title;inp.oninput=()=>it.title=inp.value;sel.onchange=()=>it.cat=sel.value;
    st.textContent=it.msg;st.className="st"+(it.state==="done"?" ok":it.state==="error"?" err":"");
    if(it.state==="done"){inp.disabled=sel.disabled=true}
    q.appendChild(d);
  });
  const waiting=queue.filter(i=>i.state==="ready"||i.state==="error").length;
  $("#upAll").disabled=!waiting;$("#upAll").textContent=waiting>1?"Upload all "+waiting:"Upload";
  $("#clear").disabled=!queue.length;
}
$("#clear").onclick=()=>{queue=queue.filter(i=>i.state==="uploading");drawQueue()};

function loadImg(url){return new Promise((ok,bad)=>{const im=new Image();im.onload=()=>ok(im);im.onerror=()=>bad(new Error("can't read this image"));im.src=url})}
function toJpeg(im,w,h,q){const c=document.createElement("canvas");c.width=w;c.height=h;const x=c.getContext("2d");x.imageSmoothingQuality="high";x.drawImage(im,0,0,w,h);
  return new Promise(ok=>c.toBlob(ok,"image/jpeg",q))}

async function prepare(it){
  const im=await loadImg(it.url);
  let w=im.naturalWidth,h=im.naturalHeight;
  if(h<w)throw new Error("Landscape photo, needs portrait");
  if(w<720||h<1280)throw new Error("Too small ("+w+"x"+h+")");
  const s=Math.min(1,2560/h);const fw=Math.round(w*s),fh=Math.round(h*s);
  const full=await toJpeg(im,fw,fh,0.88);
  const tw=360,th=Math.round(fh*360/fw);
  const thumb=await toJpeg(im,tw,th,0.8);
  return {full,thumb,w:fw,h:fh};
}

$("#upAll").onclick=async()=>{
  const todo=queue.filter(i=>i.state==="ready"||i.state==="error");
  $("#upAll").disabled=true;let done=0;
  for(const it of todo){
    it.state="uploading";it.msg="Uploading...";drawQueue();
    try{
      const p=await prepare(it);
      const fd=new FormData();fd.append("full",p.full,"full.jpg");fd.append("thumb",p.thumb,"thumb.jpg");
      fd.append("w",p.w);fd.append("h",p.h);fd.append("category",it.cat);fd.append("title",it.title||"");
      await api("/admin/api/upload",{method:"POST",body:fd});
      it.state="done";it.msg="Live";
    }catch(e){if(e.message==="auth")return;it.state="error";it.msg=e.message}
    done++;$("#prog").style.width=(done*100/todo.length)+"%";$("#progTxt").textContent=done+" / "+todo.length;drawQueue();
  }
  loadLib();
};

async function loadLib(){
  const j=await api("/admin/api/list");const lib=$("#lib");lib.innerHTML="";
  const live=j.walls.filter(w=>w.live).length;$("#count").textContent=live+" live, "+(j.walls.length-live)+" hidden";
  for(const w of j.walls){
    const d=document.createElement("div");d.className="item"+(w.live?"":" hidden");
    const cat=(CATS.find(c=>c[0]===w.category)||["",w.category])[1];
    d.innerHTML='<img loading="lazy" src="/img/thumb/'+w.id+'.jpg"><div class="f"><b style="font-size:14px"></b><span class="st"></span><div class="act"><button data-a="t">'+(w.live?"Hide":"Show")+'</button><button data-a="d">Delete</button></div></div>';
    d.querySelector("b").textContent=w.title||"(no title)";
    d.querySelector(".st").textContent=cat+", "+new Date(w.created_at).toLocaleDateString()+(w.live?"":", hidden");
    d.querySelector('[data-a="t"]').onclick=async()=>{await api("/admin/api/toggle",{method:"POST",body:JSON.stringify({id:w.id})});loadLib()};
    d.querySelector('[data-a="d"]').onclick=async()=>{if(!confirm("Delete this wallpaper for good?"))return;await api("/admin/api/delete",{method:"POST",body:JSON.stringify({id:w.id})});loadLib()};
    lib.appendChild(d);
  }
}
drawQueue();start();
</script></body></html>`;
