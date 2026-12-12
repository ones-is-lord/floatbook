/*
 * This file is auto-generated.  DO NOT MODIFY.
 * Using: /usr/bin/aidl -o/root/.buddy/work/chats/so-i-want-to-make-an-android-cli-048567/floatbook/app/src/main/java -I/root/.buddy/work/chats/so-i-want-to-make-an-android-cli-048567/floatbook/app/src/main/aidl /root/.buddy/work/chats/so-i-want-to-make-an-android-cli-048567/floatbook/app/src/main/aidl/com/buddyapps/floatbook/IFloatBookShizuku.aidl
 *
 * DO NOT CHECK THIS FILE INTO A CODE TREE (e.g. git, etc..).
 * ALWAYS GENERATE THIS FILE FROM UPDATED AIDL COMPILER
 * AS A BUILD INTERMEDIATE ONLY. THIS IS NOT SOURCE CODE.
 */
package com.buddyapps.floatbook;
public interface IFloatBookShizuku extends android.os.IInterface
{
  /** Default implementation for IFloatBookShizuku. */
  public static class Default implements com.buddyapps.floatbook.IFloatBookShizuku
  {
    @Override public void destroy() throws android.os.RemoteException
    {
    }
    @Override public java.lang.String execShell(java.lang.String command) throws android.os.RemoteException
    {
      return null;
    }
    @Override public java.lang.String readClipboardText() throws android.os.RemoteException
    {
      return null;
    }
    @Override public boolean writeClipboardText(java.lang.String text) throws android.os.RemoteException
    {
      return false;
    }
    @Override public java.lang.String grantSelfPermissions(java.lang.String packageName) throws android.os.RemoteException
    {
      return null;
    }
    @Override
    public android.os.IBinder asBinder() {
      return null;
    }
  }
  /** Local-side IPC implementation stub class. */
  public static abstract class Stub extends android.os.Binder implements com.buddyapps.floatbook.IFloatBookShizuku
  {
    /** Construct the stub and attach it to the interface. */
    @SuppressWarnings("this-escape")
    public Stub()
    {
      this.attachInterface(this, DESCRIPTOR);
    }
    /**
     * Cast an IBinder object into an com.buddyapps.floatbook.IFloatBookShizuku interface,
     * generating a proxy if needed.
     */
    public static com.buddyapps.floatbook.IFloatBookShizuku asInterface(android.os.IBinder obj)
    {
      if ((obj==null)) {
        return null;
      }
      android.os.IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
      if (((iin!=null)&&(iin instanceof com.buddyapps.floatbook.IFloatBookShizuku))) {
        return ((com.buddyapps.floatbook.IFloatBookShizuku)iin);
      }
      return new com.buddyapps.floatbook.IFloatBookShizuku.Stub.Proxy(obj);
    }
    @Override public android.os.IBinder asBinder()
    {
      return this;
    }
    @Override public boolean onTransact(int code, android.os.Parcel data, android.os.Parcel reply, int flags) throws android.os.RemoteException
    {
      java.lang.String descriptor = DESCRIPTOR;
      if (code >= android.os.IBinder.FIRST_CALL_TRANSACTION && code <= android.os.IBinder.LAST_CALL_TRANSACTION) {
        data.enforceInterface(descriptor);
      }
      if (code == INTERFACE_TRANSACTION) {
        reply.writeString(descriptor);
        return true;
      }
      switch (code)
      {
        case TRANSACTION_destroy:
        {
          this.destroy();
          reply.writeNoException();
          break;
        }
        case TRANSACTION_execShell:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _result = this.execShell(_arg0);
          reply.writeNoException();
          reply.writeString(_result);
          break;
        }
        case TRANSACTION_readClipboardText:
        {
          java.lang.String _result = this.readClipboardText();
          reply.writeNoException();
          reply.writeString(_result);
          break;
        }
        case TRANSACTION_writeClipboardText:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.writeClipboardText(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_grantSelfPermissions:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _result = this.grantSelfPermissions(_arg0);
          reply.writeNoException();
          reply.writeString(_result);
          break;
        }
        default:
        {
          return super.onTransact(code, data, reply, flags);
        }
      }
      return true;
    }
    private static class Proxy implements com.buddyapps.floatbook.IFloatBookShizuku
    {
      private android.os.IBinder mRemote;
      Proxy(android.os.IBinder remote)
      {
        mRemote = remote;
      }
      @Override public android.os.IBinder asBinder()
      {
        return mRemote;
      }
      public java.lang.String getInterfaceDescriptor()
      {
        return DESCRIPTOR;
      }
      @Override public void destroy() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_destroy, _data, _reply, 0);
          _reply.readException();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
      }
      @Override public java.lang.String execShell(java.lang.String command) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.lang.String _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(command);
          boolean _status = mRemote.transact(Stub.TRANSACTION_execShell, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readString();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }
      @Override public java.lang.String readClipboardText() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.lang.String _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_readClipboardText, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readString();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }
      @Override public boolean writeClipboardText(java.lang.String text) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(text);
          boolean _status = mRemote.transact(Stub.TRANSACTION_writeClipboardText, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }
      @Override public java.lang.String grantSelfPermissions(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.lang.String _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_grantSelfPermissions, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readString();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }
    }
    static final int TRANSACTION_destroy = (android.os.IBinder.FIRST_CALL_TRANSACTION + 16777114);
    static final int TRANSACTION_execShell = (android.os.IBinder.FIRST_CALL_TRANSACTION + 1);
    static final int TRANSACTION_readClipboardText = (android.os.IBinder.FIRST_CALL_TRANSACTION + 2);
    static final int TRANSACTION_writeClipboardText = (android.os.IBinder.FIRST_CALL_TRANSACTION + 3);
    static final int TRANSACTION_grantSelfPermissions = (android.os.IBinder.FIRST_CALL_TRANSACTION + 4);
  }
  /** @hide */
  public static final java.lang.String DESCRIPTOR = "com.buddyapps.floatbook.IFloatBookShizuku";
  public void destroy() throws android.os.RemoteException;
  public java.lang.String execShell(java.lang.String command) throws android.os.RemoteException;
  public java.lang.String readClipboardText() throws android.os.RemoteException;
  public boolean writeClipboardText(java.lang.String text) throws android.os.RemoteException;
  public java.lang.String grantSelfPermissions(java.lang.String packageName) throws android.os.RemoteException;
}
