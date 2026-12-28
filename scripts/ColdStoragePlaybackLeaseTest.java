package org.telegram.ui;
import android.net.Uri;
import androidx.media3.datasource.*;
import java.io.*;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
public class ColdStoragePlaybackLeaseTest {
 static class Bytes extends BaseDataSource {
  final CountDownLatch entered=new CountDownLatch(1), cancelled=new CountDownLatch(1);
  int closes; boolean block;
  Bytes(boolean block){super(true);this.block=block;}
  public long open(DataSpec value){return 100;}
  public Uri getUri(){return null;}
  public int read(byte[] value,int offset,int count)throws IOException{
   entered.countDown(); if(block)try{if(!cancelled.await(2,TimeUnit.SECONDS))throw new IOException();}catch(InterruptedException e){throw new IOException(e);}
   Arrays.fill(value,offset,offset+count,(byte)7);return count;
  }
  public void close(){if(closes==0)closes++;cancelled.countDown();}
 }
 public static void main(String[] args)throws Exception{
  Bytes bytes=new Bytes(true);ColdStoragePlaybackLease lease=new ColdStoragePlaybackLease(()->bytes);
  DataSource source=lease.createDataSource(); source.open(new DataSpec(0,-1));byte[] result=new byte[32];AtomicReference<Throwable> error=new AtomicReference<>();
  Thread read=new Thread(()->{try{source.read(result,0,result.length);}catch(Throwable e){error.set(e);}});read.start();assert bytes.entered.await(1,TimeUnit.SECONDS);
  lease.close();read.join(2000);assert !read.isAlive();assert error.get() instanceof InterruptedIOException;
  assert Arrays.equals(result,new byte[result.length]);assert lease.activeSources()==0;assert bytes.closes==1;
  try{source.open(new DataSpec(0,-1));throw new AssertionError();}catch(InterruptedIOException expected){}
  try{lease.createDataSource();throw new AssertionError();}catch(IllegalStateException expected){}
  lease.close();assert bytes.closes==1;
  Bytes normal=new Bytes(false);ColdStoragePlaybackLease next=new ColdStoragePlaybackLease(()->normal);DataSource nextSource=next.createDataSource();nextSource.open(new DataSpec(0,-1));
  assert nextSource.read(result,0,32)==32;next.close();assert normal.closes==1;assert next.activeSources()==0;
  System.out.println("PASS per-file close, pending-read cancellation, no late bytes, late-open rejection, next-file isolation");
 }
}
