#!/usr/bin/python3
"""Native BT Store on Linux. PackageKit retains all authorization checks."""
import gi
gi.require_version('Gtk','3.0')
from gi.repository import Gtk,GLib
import os, re, subprocess, sys, threading
from pathlib import Path
sys.path.insert(0,'/usr/local/lib/btos')
from updater import current,auto_enabled,set_auto,CONFIG
PACKAGES=[('VLC','vlc','Odtwarzacz muzyki i filmów'),('GIMP','gimp','Edycja grafiki'),('LibreOffice','libreoffice','Dokumenty i arkusze'),('Geany','geany','Edytor kodu'),('Audacity','audacity','Edycja dźwięku'),('FileZilla','filezilla','Klient FTP/SFTP'),('Inkscape','inkscape','Grafika wektorowa'),('SuperTux','supertux','Gra platformowa')]
class Store(Gtk.Window):
    def __init__(self):
        super().__init__(title='BT Store');self.set_default_size(850,680);self.set_border_width(18);self.busy=False;self.buttons=[]
        self.connect('destroy',Gtk.main_quit)
        box=Gtk.Box(orientation=Gtk.Orientation.VERTICAL,spacing=12);self.add(box)
        title=Gtk.Label();title.set_markup('<span size="xx-large" weight="bold">BT Store</span>');title.set_xalign(0);box.pack_start(title,False,False,0)
        note=Gtk.Label(label='Aplikacje BTOS oraz pakiety z podpisanych repozytoriów Debiana.');note.set_line_wrap(True);note.set_xalign(0);box.pack_start(note,False,False,0)
        switch=Gtk.CheckButton(label='Automatycznie aktualizuj nasze aplikacje (tylko na moim koncie)');switch.set_active(auto_enabled());switch.connect('toggled',lambda b:set_auto(b.get_active()));box.pack_start(switch,False,False,0)
        sc=Gtk.ScrolledWindow();sc.set_policy(Gtk.PolicyType.NEVER,Gtk.PolicyType.AUTOMATIC);box.pack_start(sc,True,True,0)
        self.rows=Gtk.Box(orientation=Gtk.Orientation.VERTICAL,spacing=9);sc.add(self.rows)
        for id,name in [('internet-explorer','Internet Explorer'),('btstore','BT Store')]:
            _,rec=current(id)
            self.row(name,'Wbudowana aplikacja • '+rec['version'],'Otwórz',lambda _,i=id:subprocess.Popen(['/usr/local/bin/btos-launch',i]) if i!='btstore' else self.present(),'Aktualizuj',lambda _,i=id:self.run(['/usr/bin/python3','/usr/local/lib/btos/updater.py','--app',i]))
        self.row('Pełny katalog Debiana','Wyszukiwanie i instalacja tysięcy pakietów','Otwórz',lambda _:subprocess.Popen(['gnome-software']))
        self.row('BTBlocks','Wydania EXE i APK; brak natywnego wydania Linux','Strona projektu',lambda _:subprocess.Popen(['xdg-open','https://czekoladawedel55.github.io/Games-For-Everyone-/']))
        for name,pkg,desc in PACKAGES:self.package_row(name,pkg,desc)
        self.status=Gtk.Label(label='Gotowy');self.status.set_xalign(0);self.status.set_line_wrap(True);box.pack_start(self.status,False,False,0)
        self.progress=Gtk.ProgressBar();box.pack_start(self.progress,False,False,0)
        self.show_all()
        if not (CONFIG/'auto-updates').exists():
            dlg=Gtk.MessageDialog(transient_for=self,modal=True,message_type=Gtk.MessageType.QUESTION,buttons=Gtk.ButtonsType.YES_NO,text='Automatyczne aktualizacje naszych aplikacji?')
            dlg.format_secondary_text('BTOS będzie pobierał nowsze wersje z oficjalnego repozytorium projektu przez HTTPS, sprawdzał SHA-256 i aktualizował pliki tylko na Twoim koncie. To nie jest osobno podpisane repozytorium. Ustawienie możesz zmienić w sklepie.')
            yes=dlg.run()==Gtk.ResponseType.YES;dlg.destroy();set_auto(yes);switch.set_active(yes)
    def row(self,name,desc,action,callback,action2=None,callback2=None):
        row=Gtk.Box(spacing=10);row.set_border_width(10);info=Gtk.Box(orientation=Gtk.Orientation.VERTICAL,spacing=4)
        l=Gtk.Label();l.set_markup('<b>'+GLib.markup_escape_text(name)+'</b>');l.set_xalign(0);info.pack_start(l,False,False,0)
        l=Gtk.Label(label=desc);l.set_xalign(0);l.set_line_wrap(True);info.pack_start(l,False,False,0);row.pack_start(info,True,True,0)
        for caption,cb in [(action,callback),(action2,callback2)]:
            if caption:
                b=Gtk.Button(label=caption);b.connect('clicked',cb);row.pack_start(b,False,False,0);self.buttons.append(b)
        self.rows.pack_start(row,False,False,0);self.rows.pack_start(Gtk.Separator(),False,False,0)
    def package_row(self,name,pkg,desc):
        installed=subprocess.run(['dpkg-query','-W','-f=${Status}',pkg],capture_output=True,text=True).stdout.strip()=='install ok installed'
        if installed:self.row(name,desc+' • zainstalowana','Otwórz',lambda _,p=pkg:subprocess.Popen([p]))
        else:self.row(name,desc,'Zainstaluj',lambda _,p=pkg,n=name:self.install(n,p))
    def install(self,name,pkg):
        if self.busy or pkg not in {x[1] for x in PACKAGES}:return
        dlg=Gtk.MessageDialog(transient_for=self,modal=True,message_type=Gtk.MessageType.QUESTION,buttons=Gtk.ButtonsType.OK_CANCEL,text='Zainstalować '+name+'?')
        dlg.format_secondary_text('Pakiet zostanie pobrany z repozytorium Debiana. System może poprosić o hasło administratora.');ok=dlg.run()==Gtk.ResponseType.OK;dlg.destroy()
        if ok:self.run(['pkcon','--plain','--noninteractive','install',pkg])
    def run(self,cmd):
        if self.busy:return
        self.busy=True
        for b in self.buttons:b.set_sensitive(False)
        self.status.set_text('Rozpoczynanie…');self.progress.set_fraction(0)
        def work():
            code=1
            try:
                env={**os.environ,'LC_ALL':'C'}
                with subprocess.Popen(cmd,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True,bufsize=1,env=env) as p:
                    for line in p.stdout:
                        line=line.strip()
                        if line:GLib.idle_add(self.report,line)
                    code=p.wait()
            except Exception as e:GLib.idle_add(self.report,str(e))
            GLib.idle_add(self.done,code)
        threading.Thread(target=work,daemon=True).start()
    def report(self,line):
        self.status.set_text(line[:350]);m=re.search(r'(?:Percentage\s*:\s*|)(\d{1,3})\s*%',line)
        if m:self.progress.set_fraction(min(100,int(m.group(1)))/100)
        else:self.progress.pulse()
        return False
    def done(self,code):
        self.busy=False
        for b in self.buttons:b.set_sensitive(True)
        self.status.set_text('Zakończono pomyślnie. Odśwież sklep, aby zobaczyć nową wersję.' if code==0 else 'Operacja nie powiodła się lub została anulowana (kod '+str(code)+').')
        self.progress.set_fraction(1 if code==0 else 0);return False
if __name__=='__main__':
    if os.geteuid()==0:raise SystemExit('Use BT Store as desktop user')
    Store();Gtk.main()
