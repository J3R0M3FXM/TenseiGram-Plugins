from pathlib import Path
import re,struct,subprocess,tempfile,unittest
ROOT=Path(__file__).resolve().parents[1]

def block(source,signature):
 start=source.index(signature); brace=source.index('{',start); depth=1;end=brace+1
 while depth:
  depth+= (source[end]=='{')-(source[end]=='}');end+=1
 return source[start:end]

def string(value):
 data=value.encode();raw=bytes([len(data)])+data;return raw+b'\0'*((-len(raw))%4)
def integer(value):return struct.pack('<I',value&0xffffffff)
def long(value):return struct.pack('<q',value)

class BotReactionUpdatesTest(unittest.TestCase):
 def test_network_frames_decode_roundtrip_and_keep_qts_and_following_update(self):
  tl=(ROOT/'TMessagesProj/src/main/java/org/telegram/tgnet/TLRPC.java').read_text()
  updates=(ROOT/'TMessagesProj/src/main/java/org/telegram/tgnet/tl/TL_update.java').read_text()
  controller=(ROOT/'TMessagesProj/src/main/java/org/telegram/messenger/MessagesController.java').read_text()
  names=['TL_updateBotMessageReaction','TL_updateBotMessageReactions']
  for name in names:self.assertRegex(tl,rf'case TL_update\.{name}\.constructor:\s+return new TL_update\.{name}\(\);')
  classes='\n'.join(block(updates,'public static class '+name+' extends') for name in names)
  methods=block(controller,'private int getUpdateType(')+'\n'+block(controller,'private static int getUpdateQts(')
  missing=set(re.findall(r'TL_update\.(\w+)',methods))-set(names)
  stubs='\n'.join('static class '+name+' extends TLRPC.Update {int qts;}' for name in missing)
  leafnames=['TL_peerUser','TL_peerChannel','TL_peerChat','TL_reactionEmoji','TL_reactionCustomEmoji','TL_reactionEmpty','TL_reactionPaid','TL_reactionCount']
  leaves='\n'.join(block(tl,'public static class '+name+' extends') for name in leafnames)
  peer=integer(0xa2a5371e)+long(9123456789);actor=integer(0x59511722)+long(8234567890)
  emoji=integer(0x1b2286b8)+string('❤️');custom=integer(0x8935fc73)+long(71234567890123)
  vec=lambda parts:integer(0x1cb5c415)+integer(len(parts))+b''.join(parts)
  first=integer(0xac21d3ce)+peer+integer(731)+integer(1800000000)+actor+vec([emoji])+vec([custom,emoji])+integer(903)
  count=integer(0xa3d1cb80)+integer(1)+integer(2)+custom+integer(17)
  second=integer(0x09cb7759)+peer+integer(731)+integer(1800000001)+vec([count])+integer(904)
  packet=first+second+integer(0x12345678)
  harness=r'''import java.util.*;import java.nio.*;import java.nio.charset.*;import java.io.*;
public class BotReactionHarness {
 static class TLObject {static final int FLAG_0=1;static boolean hasFlag(int f,int v){return (f&v)!=0;}public void readParams(InputSerializedData s,boolean e){}public void serializeToStream(OutputSerializedData s){}}
 static class InputSerializedData {ByteBuffer b;InputSerializedData(byte[] v){b=ByteBuffer.wrap(v).order(ByteOrder.LITTLE_ENDIAN);}int readInt32(boolean e){return b.getInt();}long readInt64(boolean e){return b.getLong();}String readString(boolean e){int n=b.get()&255;int header=1;if(n==254){n=(b.get()&255)|((b.get()&255)<<8)|((b.get()&255)<<16);header=4;}byte[] value=new byte[n];b.get(value);b.position(b.position()+((4-(n+header)%4)%4));return new String(value,StandardCharsets.UTF_8);}}
 static class OutputSerializedData {ByteArrayOutputStream b=new ByteArrayOutputStream();void writeInt32(int v){for(int i=0;i<4;i++)b.write(v>>>(8*i));}void writeInt64(long v){for(int i=0;i<8;i++)b.write((int)(v>>>(8*i)));}void writeString(String value){byte[] v=value.getBytes(StandardCharsets.UTF_8);if(v.length>=254)throw new AssertionError();b.write(v.length);b.writeBytes(v);for(int i=0;i<(4-(v.length+1)%4)%4;i++)b.write(0);}}
 interface Decoder<T>{T decode(InputSerializedData s,int c,boolean e);}
 static class Vector {static <T extends TLObject> ArrayList<T> deserialize(InputSerializedData s,Decoder<T> decoder,boolean e){check(s.readInt32(e)==0x1cb5c415);int n=s.readInt32(e);check(n>=0&&n<10000);ArrayList<T> values=new ArrayList<>();for(int i=0;i<n;i++)values.add(decoder.decode(s,s.readInt32(e),e));return values;}static void serialize(OutputSerializedData s,List<? extends TLObject> values){s.writeInt32(0x1cb5c415);s.writeInt32(values.size());for(TLObject v:values)v.serializeToStream(s);}}
 static class TLRPC {
  static class Update extends TLObject {}
  static class Peer extends TLObject {long user_id,channel_id,chat_id;static Peer TLdeserialize(InputSerializedData s,int c,boolean e){Peer p=c==0x59511722?new TL_peerUser():c==0xa2a5371e?new TL_peerChannel():c==0x36c6019a?new TL_peerChat():null;check(p!=null);p.readParams(s,e);return p;}}
  static class Reaction extends TLObject {static Reaction TLdeserialize(InputSerializedData s,int c,boolean e){Reaction r=c==0x1b2286b8?new TL_reactionEmoji():c==0x8935fc73?new TL_reactionCustomEmoji():c==0x79f5d419?new TL_reactionEmpty():c==0x523da4eb?new TL_reactionPaid():null;check(r!=null);r.readParams(s,e);return r;}}
  static class ReactionCount extends TLObject {int flags,chosen_order,count;boolean chosen;Reaction reaction;static ReactionCount TLdeserialize(InputSerializedData s,int c,boolean e){check(c==0xa3d1cb80);ReactionCount r=new TL_reactionCount();r.readParams(s,e);return r;}}
 LEAVES
 }
 static class TL_update {CLASSES
 STUBS }
 METHODS
 static void check(boolean value){if(!value)throw new AssertionError();}
 public static void main(String[] args){byte[] bytes=Base64.getDecoder().decode(args[0]);InputSerializedData input=new InputSerializedData(bytes);BotReactionHarness h=new BotReactionHarness();
 check(input.readInt32(true)==TL_update.TL_updateBotMessageReaction.constructor);TL_update.TL_updateBotMessageReaction one=new TL_update.TL_updateBotMessageReaction();one.readParams(input,true);
 check(one.peer.channel_id==9123456789L&&one.actor.user_id==8234567890L&&one.msg_id==731&&one.date==1800000000&&one.qts==903);
 check(one.old_reactions.size()==1&&one.new_reactions.size()==2);check(((TLRPC.TL_reactionCustomEmoji)one.new_reactions.get(0)).document_id==71234567890123L);
 check(h.getUpdateType(one)==1&&getUpdateQts(one)==903);
 check(input.readInt32(true)==TL_update.TL_updateBotMessageReactions.constructor);TL_update.TL_updateBotMessageReactions two=new TL_update.TL_updateBotMessageReactions();two.readParams(input,true);
 check(two.qts==904&&two.reactions.size()==1&&two.reactions.get(0).count==17&&two.reactions.get(0).chosen_order==2);check(h.getUpdateType(two)==1&&getUpdateQts(two)==904);
 check(input.readInt32(true)==0x12345678&&!input.b.hasRemaining());OutputSerializedData output=new OutputSerializedData();one.serializeToStream(output);two.serializeToStream(output);output.writeInt32(0x12345678);check(Arrays.equals(bytes,output.b.toByteArray()));
 try{InputSerializedData broken=new InputSerializedData(Arrays.copyOf(bytes,20));broken.readInt32(true);new TL_update.TL_updateBotMessageReaction().readParams(broken,true);throw new AssertionError("truncated update accepted");}catch(BufferUnderflowException expected){}
 }
}'''.replace('LEAVES',leaves).replace('CLASSES',classes).replace('STUBS',stubs).replace('METHODS',methods)
  with tempfile.TemporaryDirectory(prefix='onegram-bot-reactions-') as folder:
   file=Path(folder)/'BotReactionHarness.java';file.write_text(harness)
   result=subprocess.run(['javac','-d',folder,str(file)],capture_output=True,text=True);self.assertEqual(result.returncode,0,result.stderr)
   import base64
   result=subprocess.run(['java','-cp',folder,'BotReactionHarness',base64.b64encode(packet).decode()],capture_output=True,text=True);self.assertEqual(result.returncode,0,result.stderr)
