import subprocess,sys,time,re,json,xml.etree.ElementTree as ET
from pathlib import Path
ADB=r'D:\SDK\platform-tools\adb.exe'
OUT=Path(r'D:\Projects\Meituan-Takeaway\作业提交_20261127')
OUT.mkdir(exist_ok=True)
(OUT/'运行截图').mkdir(exist_ok=True)
def run(*args):return subprocess.check_output([ADB,'-s','emulator-5554',*args]).decode('utf-8',errors='replace')
def ui():
 run('shell','uiautomator','dump','/sdcard/submission.xml')
 return ET.fromstring(run('shell','cat','/sdcard/submission.xml'))
def nodes():return list(ui().iter('node'))
def tap(value):
 ns=nodes(); matches=[n for n in ns if n.get('resource-id')=='com.example.order:id/'+value or n.get('text')==value]
 if not matches:raise RuntimeError('Missing '+value+' '+str([(n.get('text'),n.get('resource-id')) for n in ns]))
 n=matches[0];b=list(map(int,re.findall(r'\d+',n.get('bounds'))));run('shell','input','tap',str((b[0]+b[2])//2),str((b[1]+b[3])//2));time.sleep(.8)
def enter(key,value):
 tap(key);run('shell','input','keyevent','123');run('shell','input','keyevent','--longpress','67');run('shell','input','text',value);run('shell','input','keyevent','4')
def shot(name):
 time.sleep(1);run('shell','screencap','-p','/sdcard/submission.png');run('pull','/sdcard/submission.png',str(OUT/'运行截图'/(name+'.png')))
if __name__=='__main__':
 action=sys.argv[1]
 if action=='dump':print(json.dumps([(n.get('text'),n.get('resource-id'),n.get('bounds')) for n in nodes() if n.get('text') or n.get('clickable')=='true'],ensure_ascii=False))
 elif action=='tap':tap(sys.argv[2])
 elif action=='enter':enter(sys.argv[2],sys.argv[3])
 elif action=='shot':shot(sys.argv[2])
 elif action=='login':
  shot('01_登录页面');enter('editText1','08192977');enter('editText2','123456');tap('button1');time.sleep(4);shot('02_外卖首页')
