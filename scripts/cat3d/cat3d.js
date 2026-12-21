// 用簡單幾何（球、膠囊、圓錐）拼成的 3D 橘白貓，給網頁桌寵用
import {WebGLRenderer,Scene,PerspectiveCamera,Group,Mesh,SphereGeometry,CapsuleGeometry,ConeGeometry,CircleGeometry,
  MeshLambertMaterial,MeshBasicMaterial,HemisphereLight,DirectionalLight,SRGBColorSpace} from 'three';

const ORANGE=0xf2a14a,DARK=0xd9822f,WHITE=0xfff6ea,PINK=0xf3a0a6,EYE=0x2b2222;
const lam=c=>new MeshLambertMaterial({color:c});
const M={o:lam(ORANGE),d:lam(DARK),w:lam(WHITE),p:lam(PINK),e:new MeshBasicMaterial({color:EYE}),h:new MeshBasicMaterial({color:0xffffff})};
const ball=(r,m,seg=24)=>new Mesh(new SphereGeometry(r,seg,Math.round(seg*0.75)),m);
const lerp=(a,b,t)=>a+(b-a)*t;

function buildCat(){
  const root=new Group(),body=new Group();root.add(body);
  // 身體
  const torso=ball(0.72,M.o);torso.scale.set(1.05,0.68,0.66);body.add(torso);
  const belly=ball(0.6,M.w);belly.scale.set(0.95,0.55,0.6);belly.position.set(0.12,-0.12,0);body.add(belly);
  const chest=ball(0.38,M.w);chest.scale.set(0.7,0.95,0.9);chest.position.set(0.62,0.02,0);body.add(chest);
  for(const x of [-0.35,-0.05,0.25]){const s=ball(0.5,M.d,16);s.scale.set(0.12,0.4,0.62);s.position.set(x,0.18,0);s.rotation.z=0.1;body.add(s)}
  // 頭
  const head=new Group();head.position.set(0.8,0.5,0);body.add(head);
  const skull=ball(0.48,M.o);skull.scale.set(0.95,0.86,1);head.add(skull);
  const cheekL=ball(0.22,M.w);cheekL.position.set(0.3,-0.16,0.13);cheekL.scale.set(0.8,0.75,1);head.add(cheekL);
  const cheekR=cheekL.clone();cheekR.position.z=-0.13;head.add(cheekR);
  const chin=ball(0.14,M.w);chin.position.set(0.3,-0.28,0);head.add(chin);
  const nose=ball(0.05,M.p,12);nose.scale.set(0.8,0.7,1.2);nose.position.set(0.47,-0.07,0);head.add(nose);
  const eyes=[];
  for(const z of [0.19,-0.19]){const g=new Group();g.position.set(0.37,0.06,z);g.rotation.y=z>0?-0.45:0.45;
    const e=ball(0.075,M.e,16);e.scale.set(0.6,1,1);g.add(e);const hl=ball(0.022,M.h,8);hl.position.set(0.04,0.03,z>0?0.015:-0.015);g.add(hl);head.add(g);eyes.push(g)}
  for(const z of [0.24,-0.24]){const ear=new Group();ear.position.set(-0.02,0.4,z);ear.rotation.x=z>0?0.35:-0.35;
    const c=new Mesh(new ConeGeometry(0.2,0.42,16),M.o);ear.add(c);const i=new Mesh(new ConeGeometry(0.12,0.28,12),M.p);i.position.set(0.06,-0.03,0);ear.add(i);head.add(ear)}
  const stripe=ball(0.2,M.d,12);stripe.scale.set(0.5,0.25,0.35);stripe.position.set(0.05,0.38,0);head.add(stripe);
  // 腳：每隻腳一個樞紐，方便擺動
  const legs=[];
  for(const [x,z] of [[0.5,0.24],[0.5,-0.24],[-0.48,0.26],[-0.48,-0.26]]){
    const hip=new Group();hip.position.set(x,-0.18,z);body.add(hip);
    const leg=new Mesh(new CapsuleGeometry(0.12,0.32,6,12),x>0?M.w:M.o);leg.position.y=-0.24;hip.add(leg);
    const paw=ball(0.13,M.w,14);paw.scale.set(1.25,0.7,1);paw.position.set(0.04,-0.47,0);hip.add(paw);legs.push(hip)}
  // 尾巴：一節一節接起來
  const tail=[];let parent=body,px=-0.72,py=0.12;
  for(let i=0;i<6;i++){const seg=new Group();seg.position.set(i?0:px,i?0.2:py,0);parent.add(seg);
    const m=new Mesh(new CapsuleGeometry(0.075-i*0.004,0.14,4,10),i%2?M.d:M.o);m.position.y=0.1;seg.add(m);tail.push(seg);parent=seg}
  // 影子
  const sh=new Mesh(new CircleGeometry(0.9,32),new MeshBasicMaterial({color:0x000000,transparent:true,opacity:0.16}));
  sh.rotation.x=-Math.PI/2;sh.scale.set(1.2,0.6,1);sh.position.y=0.01;root.add(sh);
  return {root,body,head,eyes,legs,tail,shadow:sh};
}

export function createCat3D(canvas){
  let renderer;
  try{renderer=new WebGLRenderer({canvas,alpha:true,antialias:true,powerPreference:'low-power'})}catch(e){return null}
  renderer.outputColorSpace=SRGBColorSpace;
  renderer.setPixelRatio(Math.min(2,window.devicePixelRatio||1));
  const scene=new Scene(),cam=new PerspectiveCamera(30,1,0.1,50);
  cam.position.set(0,2.1,6.2);cam.lookAt(0,0.75,0);
  scene.add(new HemisphereLight(0xffffff,0xb08060,1.6));
  const sun=new DirectionalLight(0xffffff,1.4);sun.position.set(2,4,5);scene.add(sun);
  const C=buildCat();scene.add(C.root);
  const st={mode:'idle',dir:-1,pet:false,hungry:false};
  const cur={yaw:-1.2,bodyY:0.95,tilt:0,lean:0,headY:0,headZ:0,eye:1,legs:0,tuck:0,held:0};
  let t=0,last=performance.now(),raf=0,running=false,blink=0,nextBlink=2;
  function size(){const w=canvas.clientWidth||96,h=canvas.clientHeight||96;renderer.setSize(w,h,false);cam.aspect=w/h;cam.updateProjectionMatrix()}
  function frame(now){raf=requestAnimationFrame(frame);
    const dt=Math.min(0.05,(now-last)/1000);if(dt<1/32)return;last=now;t+=dt;
    const m=st.mode,walk=m==='walk'||m==='run',sleep=m==='sleep',held=m==='held',k=Math.min(1,dt*8);
    // 目標姿勢
    const yaw=walk?(st.dir>0?-0.3:Math.PI+0.3):sleep?-1.35:held?-1.45:-1.1;
    let dy=yaw-cur.yaw;while(dy>Math.PI)dy-=2*Math.PI;while(dy<-Math.PI)dy+=2*Math.PI;cur.yaw+=dy*Math.min(1,dt*6);
    cur.bodyY=lerp(cur.bodyY,sleep?0.42:held?1.1:0.95,k);
    cur.tuck=lerp(cur.tuck,sleep?1:0,k);cur.held=lerp(cur.held,held?1:0,k);
    const sp=m==='run'?16:walk?9:0;
    // 眨眼
    if(t>nextBlink){blink=0.15;nextBlink=t+2+Math.random()*3}blink=Math.max(0,blink-dt);
    const eyeT=sleep?0.12:st.pet?0.25:blink>0?0.15:st.hungry?1.25:1;cur.eye=lerp(cur.eye,eyeT,Math.min(1,dt*14));
    // 套用
    C.root.rotation.y=cur.yaw;
    C.body.position.y=cur.bodyY+(walk?Math.abs(Math.sin(t*sp))*0.06:0)+(sleep?Math.sin(t*1.6)*0.015:0);
    C.body.rotation.z=held?Math.sin(t*3)*0.12:0;C.root.rotation.z=held?Math.sin(t*3)*0.15:0;
    C.body.scale.set(1,sleep?1+Math.sin(t*1.6)*0.02:1,1);
    C.legs.forEach((g,i)=>{const ph=(i===0||i===3)?0:Math.PI,front=i<2;
      let r=walk?Math.sin(t*sp+ph)*0.55:0;
      r=lerp(r,front?1.45:-1.45,cur.tuck);           // 睡覺：前腳往前收、後腳往後收
      r=lerp(r,Math.sin(t*3+i)*0.25,cur.held);       // 拎著：腳晃來晃去
      g.rotation.z=r});
    const headTurn=sleep?-0.2:walk?0:-0.25+Math.sin(t*0.7)*0.15;
    C.head.rotation.y=lerp(C.head.rotation.y,headTurn,k);
    C.head.rotation.z=lerp(C.head.rotation.z,sleep?-0.45:st.pet?0.15:walk?-0.05:0.05,k);
    C.head.rotation.x=lerp(C.head.rotation.x,st.pet?0.3+Math.sin(t*6)*0.08:sleep?0.2:0,k);
    C.head.position.y=lerp(C.head.position.y,sleep?0.25:0.5,k);
    C.eyes.forEach(e=>e.scale.y=cur.eye);
    C.tail.forEach((s,i)=>{
      const wag=st.pet?Math.sin(t*8+i*0.5)*0.25:Math.sin(t*(walk?5:2)+i*0.6)*(0.12+i*0.02);
      s.rotation.z=i===0?lerp(-0.4,-1.9,cur.tuck)+(walk?0.25:0):lerp(walk?-0.12:-0.25,-0.05,cur.tuck)+wag*(1-cur.tuck);
      s.rotation.x=cur.tuck*0.45});
    C.shadow.scale.set(1.2-cur.held*0.5,0.6-cur.held*0.25,1);C.shadow.position.y=0.01-cur.held*0.5;
    renderer.render(scene,cam)}
  const api={
    set(o){Object.assign(st,o)},
    start(){if(running)return;running=true;size();last=performance.now();raf=requestAnimationFrame(frame)},
    stop(){running=false;cancelAnimationFrame(raf)},
    resize:size};
  size();renderer.render(scene,cam);
  return api;
}
window.NtustCat3D=createCat3D;
