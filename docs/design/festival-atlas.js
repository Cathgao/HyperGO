// The top two rows are two lighting variants, two ink overlays, borders and particles.
// Everything below is tightly packed and anchored at Capy's feet. No runtime readback.
id => {
  const f = byId(id), tile = 448, width = tile * 3;
  const frames = [];
  const pixelsPerDp = 1.75;
  paused = true;
  exporting = true;
  dice = 100;
  pulse = 9;
  clock = 3;
  dark = false;
  const goal = shape(f, 'home', 1);
  const data = {
    sky:f.sky, moves:f.acts, pixelsPerDp, particles:f.airs.k[0].length,
    fit:round(goal.at[2] / HOLD.home[2] * 1000),
    spin:f.shape.spin ?? 0, frames:[]
  };
  // Signed thousandths, with corresponding points along the two chevrons.
  data.layers = goal.sheets.map((layer, i) => ({
    colors:layer.cols, solid:layer.solid, r:round(layer.r * 1000),
    paths:layer.runs.map((pts, j) => {
      const [arrow,a=0,b=1] = f.shape.sheets[i].runs[j].from;
      return [arrow, ...pts.flatMap(([x,y], k) => {
        if (abs(x)>.5 || abs(y)>.5) throw Error('Off-canvas geometry in '+id);
        const u = k/(pts.length-1), v = layer.solid ? 1-abs(2*u-1) : u;
        return [round(1000*lerp(a,b,v)), round(x*1000), round(y*1000)];
      })];
    })
  }));

  if (!f.quiet) {
    const h = new Home({...f, edge:null}, 0, [ledge(12,330,336,74)]);
    const frame = document.createElement('canvas');
    frame.width = 320;
    frame.height = 196;
    const pen = frame.getContext('2d', {willReadFrequently:true});
    const capture = (draw) => {
      const {width:w,height:b} = frame;
      pen.clearRect(0,0,w,b);
      pen.save();
      pen.lineCap = pen.lineJoin = 'round';
      pen.translate(160,180);
      pen.scale(pixelsPerDp*h.me.dir,pixelsPerDp);
      pen.translate(-h.me.x,-h.me.y);
      draw(pen);
      pen.restore();
      const pixels = pen.getImageData(0,0,w,b).data;
      let x0=w, x1=-1, y0=b, y1=-1;
      for (let y=0;y<b;y++) for(let x=0;x<w;x++) if(pixels[(y*w+x)*4+3]>4) {
        x0=min(x0,x); x1=max(x1,x); y0=min(y0,y); y1=max(y1,y);
      }
      if (x1<x0) throw Error('Blank frame '+id);
      const patch = pen.getImageData(x0,y0,x1-x0+1,y1-y0+1);
      frames.push({patch,dx:x0-160,dy:y0-180,index:frames.length});
    };
    h.pose(null,0,140);
    function sample(mode, count, step) {
      for(let i=0;i<count;i++) {
        clock = 1.2 + i*step;
        Object.assign(h.me,{mode,t:i*step,walk:i});
        capture(p => drawCapy(p,h.me,h));
      }
    }
    sample('rest',1,0);
    sample('walk',8,.035);
    sample('wave',8,.22);
    sample('sleep',4,.42);
    sample('held',1,0);
    sample('fall',1,0);
    for(const act of f.acts) {
      const a=ACTS[act], t=a.pose?.[1]??a.show??1;
      clock=3;
      h.pose(act,max(.03,t-1.4),['yuanxiao','mooncake','egg','boat','skate'].includes(act)?40:126);
      for(let j=0;j<36;j++) {
        capture(p => h.draw(p,0));
        for(let i=0;i<3;i++) {
          clock+=1/36; h.advance(1/36); h.loose(BLANK,1/36);
        }
      }
    }
  }
  // Trim transparent pixels. The two-pixel gutters prevent bilinear bleed at nonintegral densities.
  let x=2, y=tile*2+2, row=0;
  for(const frame of frames.sort((a,b)=>b.patch.height-a.patch.height)) {
    const {patch,dx,dy,index}=frame;
    if(x+patch.width+2>width){ y+=row+4; row=0; x=2; }
    data.frames[index]=[x,y,patch.width,patch.height,dx,dy];
    x+=patch.width+4;
    row=max(row,patch.height);
  }
  const atlas=document.createElement('canvas');
  atlas.width=width;
  atlas.height=ceil((y+row+2)/4)*4;
  const c=atlas.getContext('2d');
  for(const {index,patch} of frames) c.putImageData(patch,...data.frames[index].slice(0,2));
  const region=(x,y,w,h,draw)=>{
    c.save(); c.translate(x,y); c.beginPath(); c.rect(0,0,w,h); c.clip();
    c.lineJoin=c.lineCap='round'; draw(); c.restore();
  };
  clock=3;
  pulse=9;
  const plate=document.createElement('canvas');
  plate.width=plate.height=tile;
  // The pinwheel handle is the first vector sheet. Keep it out of the rotating glass
  // texture, and leave the hub in the stationary detail overlay.
  const pinwheel = id === 'child';
  const sheets = pinwheel ? goal.sheets.slice(1) : goal.sheets;
  for(let d=0;d<2;d++) {
    dark=!!d;
    plate.getContext('2d').clearRect(0,0,tile,tile);
    light(plate,{...goal,sheets,at:[.5,.5,1]},tile,tile,{isolated:true});
    c.drawImage(plate,d*tile,0);
    if (pinwheel) {
      // The two spare 64px strips to the right of the card borders fit the lit handle.
      const strip = 64;
      plate.getContext('2d').clearRect(0,0,tile,tile);
      light(plate,{...goal,sheets:goal.sheets.slice(0,1),at:[.5,.5,1]},tile,tile,{isolated:true});
      c.drawImage(plate,(tile-strip)/2,0,strip,tile,width-(2-d)*strip,tile,strip,tile);
    }
    region(d?0:tile*2,d?tile:0,tile,tile,()=>{
      c.translate(tile/2,tile/2); c.scale(tile,tile);
      f.shape.art?.(c,{k:1,age:9,kind:'home',flat:0,s:f.shape});
    });
    if(f.edge) region(tile,tile+d*128,768,128,()=>{
      c.scale(2,2);
      const p=ledge(0,32,384,74);
      p.col.fill(1);
      EDGE[f.edge](c,p,()=>1,f.id==='solstice'?.6:1);
    });
    f.airs.k[d].forEach((fn,i)=>c.drawImage(sprite(fn),tile+i*64,704+d*64));
  }
  exporting=false;
  return {data,image:atlas.toDataURL('image/webp',.76).split(',')[1]};
}
