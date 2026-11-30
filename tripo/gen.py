import json,os,sys,time,urllib.request,urllib.error
K=os.environ.get('TRIPO_API_KEY','').strip()
if not K: sys.exit('TRIPO_API_KEY secret is not set')
B='https://api.tripo3d.ai/v2/openapi'
def req(path,body=None):
    r=urllib.request.Request(B+path,data=json.dumps(body).encode() if body else None,headers={'Authorization':'Bearer '+K,'Content-Type':'application/json','User-Agent':'prism-protocol-ci/1.0','Accept':'application/json'},method='POST' if body else 'GET')
    try:
        with urllib.request.urlopen(r,timeout=60) as f: d=json.load(f)
    except urllib.error.HTTPError as e:
        raise RuntimeError('HTTP %s %s'%(e.code,e.read()[:400]))
    if d.get('code')!=0: raise RuntimeError(d)
    return d['data']
def run(body,limit=1500):
    tid=req('/task',body)['task_id'];print(body['type'],tid,flush=True);t=time.time()
    while time.time()-t<limit:
        time.sleep(8);d=req('/task/'+tid);s=d['status']
        if s=='success':return tid,d
        if s in('failed','cancelled','banned','expired','unknown'):raise RuntimeError(d)
    raise RuntimeError('timeout '+tid)
def url(d):
    o=d.get('output',{});return o.get('pbr_model') or o.get('model') or o.get('base_model')
print('key prefix ok:',K.startswith('tsk_'),'len',len(K))
try: print('balance',req('/user/balance'))
except Exception as e: print('balance check failed',e)
os.makedirs('out',exist_ok=True);bad=[]
for j in json.load(open('tripo/jobs.json')):
    try:
        mid,_=run({'type':'text_to_model','prompt':j['prompt'],'texture':True,'pbr':True,'texture_quality':'detailed','face_limit':40000})
        _,rd=run({'type':'animate_rig','original_model_task_id':mid,'out_format':'glb','spec':'mixamo'})
        urllib.request.urlretrieve(url(rd),'out/'+j['id']+'.glb');print('ok',j['id'],os.path.getsize('out/'+j['id']+'.glb'),flush=True)
    except Exception as e: print('FAIL',j['id'],e,flush=True);bad.append(j['id'])
if len(bad)==len(json.load(open('tripo/jobs.json'))):sys.exit('all failed')
