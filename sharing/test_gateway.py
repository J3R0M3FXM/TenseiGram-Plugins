import asyncio
from types import SimpleNamespace as NS
from gateway import pump,BLOCK
class Client:
    async def get_messages(self,peer,ids):
        assert peer=='me'
        return NS(id=ids,chat_id=42,document=NS(id=99,size=2**30),raw_text='[Cold Storage] Movie',media=1)
    def iter_download(self,media,**args):
        self.args=args
        return self
    async def close(self): self.closed=True
    def __aiter__(self):return self
    async def __anext__(self):
        self.args['offset']+=BLOCK
        return bytes([self.args['offset']//BLOCK%256])*BLOCK
class Writer:
    data=b''
    def write(self,b):self.data+=b
    async def drain(self):pass
async def test():
    client=Client()
    w=Writer()
    req=dict(message=7,document='99',size=2**30,start=4000*BLOCK-2,end=4000*BLOCK+1)
    await pump(client,42,req,w)
    assert w.data==b'OK\n'+bytes([160,160,161,161]) and client.args['limit']==2 and client.closed
    for user,doc in [(12,'99'),(42,'98')]:
        try:await pump(client,user,dict(req,document=doc),Writer())
        except ValueError:continue
        raise AssertionError()
    print('PASS: 1 GiB synthetic seek, cross-block slicing, account and document mismatch')
asyncio.run(test())
