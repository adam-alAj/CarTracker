#!/usr/bin/env python3
"""Create (or rotate) credentials. Run the printed SQL in the Supabase SQL editor.
Usage: register_device.py [existing-device-id]"""
import hashlib, secrets, sys, uuid

device = str(uuid.UUID(sys.argv[1])) if len(sys.argv) > 1 else str(uuid.uuid4())
secret, viewer = secrets.token_urlsafe(32), secrets.token_urlsafe(24)
h = lambda s: hashlib.sha256(s.encode()).hexdigest()
print(f"""SQL:
insert into public.devices values ('{device}', '\\x{h(secret)}', '\\x{h(viewer)}')
on conflict (device_id) do update set device_hash = excluded.device_hash, viewer_hash = excluded.viewer_hash;

Phone setup code (keep private): {device}.{secret}
Dashboard access key (keep private): {viewer}""")
