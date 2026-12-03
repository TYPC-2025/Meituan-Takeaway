from pathlib import Path
import json,os,subprocess
root=Path(__file__).resolve().parents[1]
config=json.loads((root/'backend/.local/database.json').read_text())
env=os.environ.copy();env['MYSQL_PWD']=config['password']
query="SHOW TABLES; SELECT status,COUNT(*) AS order_count FROM orders GROUP BY status; SELECT id,order_no,status,total,created_at FROM orders ORDER BY id DESC LIMIT 10;"
result=subprocess.run([r'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe','--no-defaults','-h127.0.0.1','-P3307','-utakeaway','--default-character-set=utf8mb4','--table','takeaway'],input=query,env=env,text=True,encoding='utf-8',capture_output=True,check=True)
print(result.stdout)
