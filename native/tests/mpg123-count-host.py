"""Independent system libmpg123 count via public C API, host only."""
import ctypes as c, pathlib,json,sys
m=c.CDLL('libmpg123.so.0');m.mpg123_init.restype=c.c_int;assert m.mpg123_init()==0
m.mpg123_new.argtypes=[c.c_char_p,c.POINTER(c.c_int)];m.mpg123_new.restype=c.c_void_p
m.mpg123_open.argtypes=[c.c_void_p,c.c_char_p];m.mpg123_getformat.argtypes=[c.c_void_p,c.POINTER(c.c_long),c.POINTER(c.c_int),c.POINTER(c.c_int)]
m.mpg123_read.argtypes=[c.c_void_p,c.c_void_p,c.c_size_t,c.POINTER(c.c_size_t)];m.mpg123_encsize.argtypes=[c.c_int];m.mpg123_delete.argtypes=[c.c_void_p]
rows=[]
try:
 for p in sorted(pathlib.Path(sys.argv[1]).glob('*.mp3')):
  error=c.c_int();h=m.mpg123_new(None,c.byref(error));assert h
  try:
   assert m.mpg123_open(h,str(p).encode())==0
   rate=c.c_long();channels=c.c_int();enc=c.c_int();assert m.mpg123_getformat(h,c.byref(rate),c.byref(channels),c.byref(enc))==0
   width=m.mpg123_encsize(enc.value);assert width>0
   total=0;buf=c.create_string_buffer(65536)
   while True:
    done=c.c_size_t();result=m.mpg123_read(h,buf,len(buf),c.byref(done));total+=done.value
    if result==-12:break
    assert result in (0,-11),result
   source=int(p.stem.split('-')[-1]);decoded=total//(channels.value*width)
   rows.append({'file':p.name,'source_frames':source,'mpg123_decoded_frames':decoded,'rate':rate.value,'channels':channels.value})
  finally:m.mpg123_delete(h)
finally:m.mpg123_exit()
print(json.dumps(rows,indent=2));print('libmpg123 mismatches',sum(r['source_frames']!=r['mpg123_decoded_frames'] for r in rows),'of',len(rows));assert all(r['source_frames']==r['mpg123_decoded_frames'] for r in rows)
