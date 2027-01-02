"""Puts six packages in a copy of the app's (empty) database, for the emulator smoke test: python3 -I seed.py <file.db> [picture | stats | history]

[picture] is a file name in the app's pictures folder, for the second package. "stats" adds pods, sensors, vials and pens, used one at a time;
"history" two medicines with the same ingredient, one of them with a time between two set, and when they were used."""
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
if sys.argv[2:] == ["stats"]:
    # name, unit, UPC, lot, size, days until its last day, and how many days ago each was started
    LASTING = [
        ("Example Pod", "pods", "099999123456", "A1204", 10, 500, [30.5, 27.3, 24.2, 15.2, 12.1, 9.3, 6.0, 2.6]),
        ("Example Pod", "pods", "099999123456", "A0907", 10, 80, [46.1, 43.0, 39.9, 36.6, 33.6]),
        ("Example Sensor", "sensors", "099999123463", "D7720", 3, -10, [45.4, 34.9, 24.6]),
        ("Example Sensor", "sensors", "099999123463", "D8105", 3, 200, [14.1, 3.8]),
        ("Example Vial", "vials", "099999123470", "B3318", 2, 120, [40.2, 11.7]),
        ("Example Pen", "pens", "099999123487", "C0456", 5, 300, [33.0, 24.1, 13.3, 4.5]),
    ]
    for i, (name, unit, upc, lot, size, days, starts) in enumerate(LASTING):
        db.execute(
            "INSERT INTO packages (id, name, ingredients, din, upc, image, size, quantity_left, unit, expiry, lot, low_at, notes, created_at, updated_at,"
            " quiet_soon, quiet_expired, quiet_low) VALUES (?,?,'[]','',?,NULL,?,?,?,?,?,1,'',?,?,0,0,0)",
            (f"last{i}", name, upc, size, size - len(starts), unit, str(today + datetime.timedelta(days)), lot, now - 47 * DAY, now),
        )
        for ago in starts:
            db.execute("INSERT INTO uses (package_id, amount, at, kind) VALUES (?, 1, ?, 'used')", (f"last{i}", now - int(ago * DAY)))
elif sys.argv[2:] == ["history"]:
    # name, strength, size, unit, hours apart, most in a day, as the box puts it, and how many hours ago how many were used
    SAME = [
        ("Pain Relief", "500 mg", 100, "tablets", 6, 8, "every 4 to 6 hours", [(3, 2), (9.5, 2), (26, 1), (30, 2)]),
        ("Night Cold", "650 mg/30 mL", 350, "mL", 0, 0, "", [(2, 30), (50, 30)]),
    ]
    for i, (name, strength, size, unit, apart, most, directions, uses) in enumerate(SAME):
        db.execute(
            "INSERT INTO packages (id, name, ingredients, din, upc, image, size, quantity_left, unit, expiry, lot, low_at, notes, created_at, updated_at,"
            " quiet_soon, quiet_expired, quiet_low, apart_hours, most_in_day, directions) VALUES (?,?,?,'','',NULL,?,?,?,?,'K2207',10,'',?,?,0,0,0,?,?,?)",
            (f"same{i}", name, json.dumps([{"name": "Acetaminophen", "strength": strength}]), size, size - sum(n for _, n in uses), unit, str(today + datetime.timedelta(450)), now - 3 * DAY, now, apart, most, directions),
        )
        for ago, amount in uses:
            db.execute("INSERT INTO uses (package_id, amount, at, kind) VALUES (?, ?, ?, 'used')", (f"same{i}", amount, now - int(ago * DAY / 24)))
elif len(sys.argv) > 2:
    db.execute("UPDATE packages SET image = ? WHERE id = 'seed1'", (sys.argv[2],))
db.commit()
db.execute("PRAGMA wal_checkpoint(TRUNCATE)")
db.execute("PRAGMA journal_mode=DELETE")
print("seeded", db.execute("SELECT count(*) FROM packages").fetchone()[0], "packages")
