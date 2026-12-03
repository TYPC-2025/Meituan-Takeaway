from pathlib import Path
import subprocess, json, secrets, time, os
root=Path('backend').resolve();local=root/'.local';local.mkdir(exist_ok=True)
bin=Path(r'C:\Program Files\MySQL\MySQL Server 8.0\bin');data=local/'mysql-data';log=local/'mysql.log'
config=local/'database.json'
if not config.exists():
 if data.exists():raise RuntimeError('Database directory exists without configuration; refusing to replace it')
 data.mkdir();subprocess.run([str(bin/'mysqld.exe'),'--no-defaults','--initialize-insecure','--basedir='+str(bin.parent),'--datadir='+str(data)],check=True,stdout=subprocess.DEVNULL,stderr=open(local/'mysql-init.log','w'))
 root_password=secrets.token_hex(24);password=secrets.token_hex(24)
 config.write_text(json.dumps({'password':password,'rootPassword':root_password}),encoding='utf-8')
 first=True
else:first=False
settings=json.loads(config.read_text())
# Only start a separate instance if project port is not responding.
import socket
s=socket.socket();listening=s.connect_ex(('127.0.0.1',3307))==0;s.close()
if not listening:
 out=open(log,'a');p=subprocess.Popen([str(bin/'mysqld.exe'),'--no-defaults','--basedir='+str(bin.parent),'--datadir='+str(data),'--port=3307','--bind-address=127.0.0.1','--mysqlx=0','--log-error='+str(local/'mysql-error.log')],stdout=out,stderr=out,creationflags=subprocess.CREATE_NO_WINDOW)
 (local/'mysql.pid').write_text(str(p.pid))
 for i in range(60):
  s=socket.socket();ok=s.connect_ex(('127.0.0.1',3307))==0;s.close()
  if ok:break
  if p.poll() is not None:raise RuntimeError('Project MySQL startup failed; check backend/.local/mysql-error.log')
  time.sleep(1)
if first:
 sql=f"CREATE DATABASE takeaway CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci; CREATE USER 'takeaway'@'127.0.0.1' IDENTIFIED BY '{settings['password']}'; GRANT SELECT,INSERT,UPDATE,DELETE,CREATE,ALTER,INDEX,REFERENCES ON takeaway.* TO 'takeaway'@'127.0.0.1'; ALTER USER 'root'@'localhost' IDENTIFIED BY '{settings['rootPassword']}';"
 result=subprocess.run([str(bin/'mysql.exe'),'--no-defaults','--host=127.0.0.1','--port=3307','--user=root'],input=sql,text=True,capture_output=True)
 if result.returncode:raise RuntimeError('Project database provisioning failed: '+result.stderr)
print('Project MySQL ready on 127.0.0.1:3307; existing MySQL80 service unchanged.')
