"""Exercise the production metadata mapping with synthetic Telegram peers."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]


class ForwardLogTest(unittest.TestCase):
    def test_poster_is_never_inferred_from_origin(self):
        source = (ROOT / 'TMessagesProj/src/main/java/org/telegram/ui/ForwardLog.java').read_text()
        mapper = source[source.index('    private static String key'):source.index('    static void incoming')]
        harness = """
        class ForwardCheck {
          static class TLRPC {
            static class User {}
            static class Chat {String title;}
            static class MessageFwdHeader {long from_id, saved_from_peer; int channel_post;}
            static class Message {
              int date; boolean out; Object action; long from_id, peer_id;
              MessageFwdHeader fwd_from;
            }
          }
          static class UserObject {static String getUserName(TLRPC.User u){return "Known";}}
          static class MessagesController {
            TLRPC.User getUser(long id){return null;}
            TLRPC.Chat getChat(long id){return null;}
          }
          static class MessageObject {
            static boolean isForwardedMessage(TLRPC.Message m){return m.fwd_from!=null;}
            static long getPeerId(long id){return id;}
          }
        """ + mapper + """
          public static void main(String[] args) {
            TLRPC.Message m = new TLRPC.Message();
            m.peer_id=-5; m.from_id=47;
            assert read(1,m,-5)==null;
            m.fwd_from=new TLRPC.MessageFwdHeader();
            m.fwd_from.from_id=91;
            Entry e=read(1,m,-5);
            assert e.poster==47 && e.origin==91;
            assert read(1,m,-6)==null;
            assert read(-1,m,-5)==null;
            m.out=true; assert read(1,m,-5)==null; m.out=false;
            MessagesController c=new MessagesController();
            m.from_id=0; assert poster(c,read(1,m,-5)).equals("Poster not shown");
            m.from_id=-7; assert poster(c,read(1,m,-5)).startsWith("Posted as ");
            m.fwd_from.channel_post=1; m.fwd_from.saved_from_peer=-7;
            assert read(1,m,-5).linked;
            m.fwd_from.from_id=0; assert read(1,m,-5).origin==0;
            assert !key(1,-5).equals(key(2,-5)) && !key(1,-5).equals(key(1,-8));
          }
        }
        """
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / 'ForwardCheck.java'
            path.write_text(harness)
            subprocess.run(['java', '-ea', str(path)], check=True)
