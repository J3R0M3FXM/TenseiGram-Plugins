"""Private Unix socket only. Never expose this process as an HTTP endpoint."""
import asyncio
import json
import os
import sys
from pathlib import Path

BLOCK = 256 * 1024

async def pump(client, owner, request, writer):
    message, document, size, start, end = (int(request[k]) for k in ('message','document','size','start','end'))
    if not (0 <= start <= end < size):
        raise ValueError('invalid range')
    msg = await client.get_messages('me', ids=message)
    if not (msg and msg.id == message and msg.chat_id == owner
            and (msg.raw_text or '').startswith('[Cold Storage] ')
            and msg.document and msg.document.id == document and msg.document.size == size):
        raise ValueError('source changed')
    offset = start // BLOCK * BLOCK
    skip = start - offset
    remaining = end - start + 1
    chunks = client.iter_download(msg.media, offset=offset, request_size=BLOCK,
                                  limit=(end-offset)//BLOCK+1, file_size=size)
    try:
        async for chunk in chunks:
            data = chunk[skip:skip+remaining]
            skip = 0
            if not data:
                raise IOError('empty chunk')
            if remaining == end-start+1:
                writer.write(b'OK\n')
            writer.write(data)
            await writer.drain()
            remaining -= len(data)
            if not remaining:
                return
        raise IOError('short source')
    finally:
        await chunks.close()

async def main():
    from telethon import TelegramClient
    os.umask(0o077)
    root = Path(os.environ.get('DATA_DIR','private'))
    root.mkdir(parents=True,exist_ok=True)
    owner = int(os.environ['OWNER_ID'])
    client = TelegramClient(str(root/'owner'),int(os.environ['API_ID']),os.environ['API_HASH'],
                            receive_updates=False, flood_sleep_threshold=0)
    if '--login' in sys.argv:
        await client.start()
    else:
        await client.connect()
    try:
        me = await client.get_me()
        if not me or me.bot or me.id != owner:
            raise RuntimeError('Sign in locally with the configured owner account')
        if '--login' in sys.argv:
            print('Owner verified')
            return
        slots = asyncio.Semaphore(8)
        async def serve(reader, writer):
            tasks=[]
            try:
                request=json.loads(await asyncio.wait_for(reader.readline(),5))
                async with slots:
                    tasks=[asyncio.create_task(pump(client,owner,request,writer)),asyncio.create_task(reader.read(1))]
                    done,_=await asyncio.wait(tasks,return_when=asyncio.FIRST_COMPLETED)
                    for t in done:
                        t.result()
            except Exception as exc:
                print(type(exc).__name__,file=sys.stderr)
            finally:
                for t in tasks:
                    t.cancel()
                await asyncio.gather(*tasks,return_exceptions=True)
                writer.close()
        async with await asyncio.start_unix_server(serve,path=str(root/'stream.sock')) as server:
            await server.serve_forever()
    finally:
        await client.disconnect()

if __name__=='__main__':
    asyncio.run(main())
