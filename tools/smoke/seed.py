"""Puts six packages in a copy of the app's (empty) database, for the emulator smoke test: python3 -I seed.py <file.db> [picture]

[picture] is a file name in the app's pictures folder, for the second package."""
import datetime
import json
import sqlite3
import sys

today = datetime.date.today()
now = int(datetime.datetime.now().timestamp() * 1000)
DAY = 86_400_000
# name, ingredient, strength, DIN, UPC, size, left, unit, days until its last day, low at
ROWS = [
    ("Ibuprofen Extra Strength", "Ibuprofen", "400 mg", "", "", 24, 9, "tablets", -28, 5),
    ("Pepcid AC Maximum Strength", "Famotidine", "20 mg", "02273357", "062600388926", 80, 52, "tablets", 34, 10),
    ("Cough Syrup DM", "Dextromethorphan", "15 mg/5 mL", "", "", 250, 40, "mL", 52, 50),
    ("Pepcid AC Maximum Strength 2", "Famotidine", "20 mg", "02273357", "062600388926", 80, 80, "tablets", 640, 10),
    ("Cold and Sinus", "Ibuprofen + Pseudoephedrine", "200 mg + 30 mg", "", "", 30, 6, "tablets", 300, 10),
    ("Vitamin D", "Cholecalciferol", "1000 IU", "", "", 100, 71, "tablets", 460, 10),
]
db = sqlite3.connect(sys.argv[1])
for i, (name, ingredient, strength, din, upc, size, left, unit, days, low) in enumerate(ROWS):
    db.execute(
        "INSERT INTO packages (id, name, ingredients, din, upc, image, size, quantity_left, unit, expiry, lot, low_at, notes, created_at, updated_at,"
        " quiet_soon, quiet_expired, quiet_low) VALUES (?,?,?,?,?,NULL,?,?,?,?,?,?,?,?,?,0,0,0)",
        (f"seed{i}", name, json.dumps([{"name": n, "strength": m} for n, m in zip(ingredient.split(" + "), strength.split(" + "))]), din, upc, size, left, unit, str(today + datetime.timedelta(days)), "K23A17" if din else "", low, "", now - (40 - i) * DAY, now),
    )
for ago, amount in ((1, 2), (4, 2), (9, 24)):
    db.execute("INSERT INTO uses (package_id, amount, at, kind) VALUES ('seed1', ?, ?, 'used')", (amount, now - ago * DAY))
if len(sys.argv) > 2:
    db.execute("UPDATE packages SET image = ? WHERE id = 'seed1'", (sys.argv[2],))
db.commit()
db.execute("PRAGMA wal_checkpoint(TRUNCATE)")
db.execute("PRAGMA journal_mode=DELETE")
print("seeded", db.execute("SELECT count(*) FROM packages").fetchone()[0], "packages")
