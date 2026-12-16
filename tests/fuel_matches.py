"""Exercise the exact Android SQL against synthetic expenses."""
import re
import sqlite3
from pathlib import Path

source=next(Path('app').rglob('FuelLink.java')).read_text()
sql=dict(re.findall(r'static final String (CANDIDATES|LINKED|UNCHANGED)="([^"]+)"',source))
db=sqlite3.connect(':memory:')
db.execute('CREATE TABLE spend(_id INTEGER PRIMARY KEY, cents INTEGER,place TEXT,spent_at INTEGER,category TEXT,fuel_source TEXT)')
db.execute("CREATE UNIQUE INDEX spend_fuel_source ON spend(fuel_source) WHERE fuel_source<>''")
db.execute("INSERT INTO spend VALUES (1,6000,'Supermarket',50,'Groceries','')")
query=lambda: list(db.execute(sql['CANDIDATES'],('6000','0','100')))
assert not query()
db.execute("INSERT INTO spend VALUES (2,6000,'Pump',50,'Fuel','')")
db.execute("INSERT INTO spend VALUES (3,6000,'Pump',100,'Fuel','')")
assert [r[0] for r in query()]==[2]
snapshot=(*query()[0],'')
update="UPDATE spend SET fuel_source='fill-a' WHERE "+sql['UNCHANGED']
assert db.execute(update,snapshot).rowcount==1
assert db.execute(update,snapshot).rowcount==0
assert not query()
db.execute("INSERT INTO spend VALUES (4,6000,'Pump',50,'Fuel','fill-b')")
assert [r[0] for r in db.execute(sql['LINKED'],('fill-b',))]==[4]
db.execute('UPDATE spend SET cents=7500 WHERE _id=2')
assert db.execute('UPDATE spend SET cents=8000 WHERE '+sql['UNCHANGED'],(*snapshot[:-1],'fill-a')).rowcount==0
assert db.execute('SELECT sum(cents) FROM spend').fetchone()[0]==25500
print('Fuel matching SQL passed')
