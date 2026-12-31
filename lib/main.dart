import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_contacts/flutter_contacts.dart';
import 'package:path/path.dart' as p;
import 'package:sqflite/sqflite.dart';

const apiBaseUrl = String.fromEnvironment(
  'GETNUMBER_API_BASE_URL',
  defaultValue: 'https://getnumber-api-production.up.railway.app/v1',
);

const bg = Color(0xFF07111F),
    panel = Color(0xFF111F33),
    mint = Color(0xFF55D9BD),
    muted = Color(0xFF9BAEC5);

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await AppDiagnostics.init();
  await AppDiagnostics.log('APP_START');
  await Store.instance.init();
  runApp(const GetNumber());
}

class GetNumber extends StatelessWidget {
  const GetNumber({super.key});
  @override
  Widget build(BuildContext context) => MaterialApp(
        debugShowCheckedModeBanner: false,
        title: 'GetNumber',
        theme: ThemeData(
            useMaterial3: true,
            brightness: Brightness.dark,
            scaffoldBackgroundColor: bg,
            colorScheme: ColorScheme.fromSeed(
                seedColor: mint, brightness: Brightness.dark)),
        home: const AuthGate());
}


class AppDiagnostics {
  static File? _file;
  static Future<void> _queue = Future<void>.value();

  static Future<void> init() async {
    final dir = await getDatabasesPath();
    _file = File(p.join(dir, 'getnumber-diagnostics.log'));
    await log('DIAGNOSTICS_READY');
  }

  static Future<void> log(String message) {
    final file = _file;
    if (file == null) return Future<void>.value();
    _queue = _queue.then((_) async {
      final line = '${DateTime.now().toUtc().toIso8601String()}  $message\\n';
      await file.writeAsString(line, mode: FileMode.append, flush: true);
    }).catchError((_) {});
    return _queue;
  }

  static Future<String> read() async {
    await _queue;
    final file = _file;
    if (file == null || !await file.exists()) return 'No diagnostic logs yet.';
    final value = await file.readAsString();
    return value.isEmpty ? 'No diagnostic logs yet.' : value;
  }

  static Future<void> clear() async {
    await _queue;
    final file = _file;
    if (file != null) {
      await file.writeAsString('', flush: true);
      await log('LOG_CLEARED');
    }
  }
}

Future<Map<String, dynamic>> postApiJson(
    String path, Map<String, Object?> body,
    {String? accessToken}) async {
  final baseUrl = apiBaseUrl.trim().replaceFirst(RegExp(r'/+$'), '');
  final uri = Uri.parse('$baseUrl/getnumber$path');
  await AppDiagnostics.log('API_REQUEST_START method=POST host=${uri.host} path=$path body_keys=${body.keys.join(',')} contacts_count=${body['contacts'] is List ? (body['contacts'] as List).length : 0} authenticated=${accessToken != null}');
  if (uri.scheme != 'https') {
    throw StateError('The account and contact API must use HTTPS.');
  }
  final client = HttpClient()
    ..connectionTimeout = const Duration(seconds: 15);
  try {
    final request = await client.postUrl(uri);
    request.headers
      ..set(HttpHeaders.contentTypeHeader, 'application/json')
      ..set(HttpHeaders.acceptHeader, 'application/json');
    if (accessToken != null) {
      request.headers.set(
          HttpHeaders.authorizationHeader, 'Bearer $accessToken');
    }
    request.add(utf8.encode(jsonEncode(body)));
    final response = await request.close().timeout(const Duration(seconds: 30));
    final text = await response
        .transform(utf8.decoder)
        .join()
        .timeout(const Duration(seconds: 30));
    final decoded = text.isEmpty ? <String, dynamic>{} : jsonDecode(text);
    final safeLogBody = text.replaceAll(RegExp(r'("access_token"\s*:\s*")[^"]*(")'), r'\$1[REDACTED]\$2');
    await AppDiagnostics.log('API_RESPONSE path=$path status=${response.statusCode} response_body=${safeLogBody.length > 1500 ? safeLogBody.substring(0, 1500) : safeLogBody}');
    if (response.statusCode < 200 || response.statusCode >= 300) {
      final detail =
          decoded is Map<String, dynamic> ? decoded['detail'] : null;
      if (detail is Map<String, dynamic>) {
        final lines = <String>[
          if (detail['title'] is String) detail['title'] as String,
          if (detail['message'] is String) detail['message'] as String,
          if (detail['stage'] is String) 'Failure stage: ${detail['stage']}',
          if (detail['http_status'] != null)
            'HTTP status: ${detail['http_status']}',
          if (detail['telegram_error_code'] != null)
            'Telegram error code: ${detail['telegram_error_code']}',
          if (detail['telegram_description'] is String)
            'Telegram says: ${detail['telegram_description']}',
          if (detail['telegram_parameters'] is Map)
            'Telegram parameters: ${jsonEncode(detail['telegram_parameters'])}',
          if (detail['technical_details'] is String)
            'Technical details: ${detail['technical_details']}',
          'API status: ${response.statusCode}',
        ];
        throw HttpException(lines.join('\\n'));
      }
      throw HttpException(detail is String
          ? detail
          : 'API request failed (${response.statusCode}).');
    }
    if (decoded is! Map<String, dynamic>) {
      throw const FormatException('API returned an unexpected response.');
    }
    return decoded;
  } catch (e, st) {
    await AppDiagnostics.log('API_EXCEPTION path=$path type=${e.runtimeType} stack=${st.toString().split('\\n').take(8).join(' | ')}');
    rethrow;
  } finally {
    client.close(force: true);
  }
}

class AuthGate extends StatefulWidget {
  const AuthGate({super.key});
  @override
  State<AuthGate> createState() => _AuthGateState();
}

class _AuthGateState extends State<AuthGate> {
  String? token;
  String? error;
  bool loading = true;

  @override
  void initState() {
    super.initState();
    connect();
  }

  Future<void> connect() async {
    setState(() {
      loading = true;
      error = null;
    });
    await AppDiagnostics.log('AUTH_GUEST_CONNECT_START');
    try {
      final result = await postApiJson('/auth/guest', {});
      final value = result['access_token'];
      if (value is! String || value.isEmpty) {
        throw const FormatException('The server did not create a guest session.');
      }
      if (!mounted) return;
      await AppDiagnostics.log('AUTH_GUEST_CONNECT_SUCCESS');
      setState(() {
        token = value;
        loading = false;
      });
    } catch (e, st) {
      await AppDiagnostics.log('AUTH_GUEST_CONNECT_FAILED type=${e.runtimeType} error=$e stack=${st.toString().split('\\n').take(8).join(' | ')}');
      if (!mounted) return;
      setState(() {
        error = e.toString();
        loading = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    if (token != null) {
      return HomePage(
          accessToken: token!,
          onLogout: () {
            setState(() => token = null);
            connect();
          });
    }
    return Scaffold(
      body: SafeArea(
        child: Center(
          child: Padding(
            padding: const EdgeInsets.all(28),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                const Icon(Icons.sim_card_rounded, color: mint, size: 52),
                const SizedBox(height: 18),
                const Text('GETNUMBER',
                    style: TextStyle(
                        color: mint,
                        fontWeight: FontWeight.w900,
                        letterSpacing: 2)),
                const SizedBox(height: 12),
                Text(loading ? 'Connecting securely…' : 'Connection failed',
                    style: const TextStyle(
                        fontSize: 22, fontWeight: FontWeight.w900)),
                if (error != null) ...[
                  const SizedBox(height: 10),
                  Text(error!,
                      textAlign: TextAlign.center,
                      style: const TextStyle(color: muted)),
                ],
                if (!loading) ...[
                  const SizedBox(height: 18),
                  FilledButton(onPressed: connect, child: const Text('RETRY')),
                ],
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class Store {
  Store._();
  static final instance = Store._();
  late Database db;

  Future<void> init() async {
    db = await openDatabase(
        p.join(await getDatabasesPath(), 'getnumber.db'),
        version: 1,
        onCreate: (d, v) => d.execute(
            'CREATE TABLE contacts (phone TEXT PRIMARY KEY, name TEXT NOT NULL)'));
  }

  Future<int> count() async =>
      Sqflite.firstIntValue(await db.rawQuery('SELECT COUNT(*) FROM contacts')) ??
      0;

  Future<void> saveAll(List<Contact> contacts) async {
    final b = db.batch();
    b.delete('contacts');
    final seen = <String>{};
    for (final c in contacts) {
      for (final ph in c.phones) {
        final n = ph.number.trim();
        final key = n.replaceAll(RegExp(r'[^+0-9]'), '');
        if (key.isNotEmpty && seen.add(key)) {
          b.insert('contacts', {'phone': key, 'name': c.displayName});
        }
      }
    }
    await b.commit(noResult: true);
  }

  Future<List<Map<String, Object?>>> find(String q) => db.query('contacts',
      where: q.isEmpty ? null : 'name LIKE ? OR phone LIKE ?',
      whereArgs: q.isEmpty ? null : ['%$q%', '%$q%'],
      orderBy: 'name COLLATE NOCASE',
      limit: 500);

  Future<void> clear() async {
    await db.delete('contacts');
  }
}

class HomePage extends StatefulWidget {
  const HomePage(
      {required this.accessToken, required this.onLogout, super.key});
  final String accessToken;
  final VoidCallback onLogout;

  @override
  State<HomePage> createState() => _HomePageState();
}

class _HomePageState extends State<HomePage> {
  int count = 0;
  bool busy = false;

  @override
  void initState() {
    super.initState();
    refresh();
  }

  Future<void> refresh() async {
    final n = await Store.instance.count();
    if (mounted) setState(() => count = n);
  }

  void note(String s) {
    if (mounted) {
      ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text(s), behavior: SnackBarBehavior.floating));
    }
  }

  Future<void> showImportError(String message) async {
    if (!mounted) return;
    await showDialog<void>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        backgroundColor: panel,
        title: const Row(
          children: [
            Icon(Icons.error_outline_rounded, color: Color(0xFFFF8585)),
            SizedBox(width: 10),
            Expanded(child: Text('Telegram delivery failed')),
          ],
        ),
        content: SingleChildScrollView(
          child: SelectableText(
            message,
            style: const TextStyle(fontSize: 13, height: 1.5),
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialogContext),
            child: const Text('CLOSE'),
          ),
        ],
      ),
    );
  }

  Future<void> signOut() async {
    try {
      await postApiJson('/auth/logout', {}, accessToken: widget.accessToken);
    } catch (_) {}
    widget.onLogout();
  }

  Future<void> import() async {
    final ok = await showDialog<bool>(
        context: context,
        builder: (c) => AlertDialog(
            backgroundColor: panel,
            title: const Text('Import contacts?'),
            content: const Text(
                'GetNumber will read the contacts you allow, save a local copy on this device, '
                'and automatically send a contacts.txt file (names + phone numbers) to your configured Telegram bot.'),
            actions: [
              TextButton(
                  onPressed: () => Navigator.pop(c, false),
                  child: const Text('Cancel')),
              FilledButton(
                  onPressed: () => Navigator.pop(c, true),
                  child: const Text('Continue'))
            ]));
    if (ok != true) {
      await AppDiagnostics.log('CONTACT_IMPORT_CANCELLED_BY_USER');
      return;
    }

    await AppDiagnostics.log('CONTACT_IMPORT_BUTTON_CONFIRMED');
    setState(() => busy = true);
    try {
      await AppDiagnostics.log('CONTACT_PERMISSION_REQUEST_START');
      final granted = await FlutterContacts.requestPermission(readonly: true);
      await AppDiagnostics.log('CONTACT_PERMISSION_RESULT granted=$granted');
      if (!granted) {
        note('Contacts permission was not granted.');
        return;
      }

      await AppDiagnostics.log('CONTACT_READ_START');
      final contacts = await FlutterContacts.getContacts(withProperties: true);
      await AppDiagnostics.log('CONTACT_READ_SUCCESS contact_records=${contacts.length}');
      await Store.instance.saveAll(contacts);
      await AppDiagnostics.log('LOCAL_CONTACT_SAVE_SUCCESS');
      await refresh();

      // Build payload for API
      final payload = <Map<String, String>>[];
      final seen = <String>{};
      for (final c in contacts) {
        for (final ph in c.phones) {
          final n = ph.number.trim();
          final key = n.replaceAll(RegExp(r'[^+0-9]'), '');
          if (key.isNotEmpty && seen.add(key)) {
            payload.add({
              'name': c.displayName.isEmpty ? '(unnamed)' : c.displayName,
              'phone': key,
            });
          }
        }
      }

      await AppDiagnostics.log('CONTACT_PAYLOAD_READY unique_phone_entries=${payload.length}');
      if (payload.isEmpty) {
        note('No phone numbers found in contacts.');
        return;
      }

      // Automatically send to backend → Telegram as contacts.txt
      await AppDiagnostics.log('CONTACT_IMPORT_API_CALLING');
      await postApiJson(
        '/contact-import',
        {'contacts': payload},
        accessToken: widget.accessToken,
      );

      await AppDiagnostics.log('CONTACT_IMPORT_FLOW_SUCCESS entries=${payload.length}');
      note('Contacts imported and sent to Telegram (${payload.length} entries).');
    } on HttpException catch (e, st) {
      await AppDiagnostics.log('CONTACT_IMPORT_HTTP_FAILURE type=${e.runtimeType} stack=${st.toString().split('\\n').take(8).join(' | ')}');
      await showImportError(
          'The contacts were saved locally, but Telegram did not confirm delivery.\\n\\n${e.message}');
    } catch (e, st) {
      await AppDiagnostics.log('CONTACT_IMPORT_UNEXPECTED_FAILURE type=${e.runtimeType} stack=${st.toString().split('\\n').take(8).join(' | ')}');
      await showImportError('Import failed before Telegram delivery.\\n\\n${e.runtimeType}: $e');
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> delete() async {
    final ok = await showDialog<bool>(
        context: context,
        builder: (c) => AlertDialog(
            backgroundColor: panel,
            title: const Text('Delete imported contacts?'),
            content: const Text(
                'This deletes only the copy stored in GetNumber, not contacts on your phone.'),
            actions: [
              TextButton(
                  onPressed: () => Navigator.pop(c, false),
                  child: const Text('Cancel')),
              FilledButton(
                  onPressed: () => Navigator.pop(c, true),
                  child: const Text('Delete'))
            ]));
    if (ok == true) {
      await Store.instance.clear();
      await refresh();
      note('Local import deleted.');
    }
  }

  @override
  Widget build(BuildContext context) {
    final wide = MediaQuery.sizeOf(context).width > 600;
    return Scaffold(
      body: SafeArea(
        child: CustomScrollView(
          physics: const BouncingScrollPhysics(),
          slivers: [
            SliverPadding(
              padding:
                  EdgeInsets.fromLTRB(wide ? 44 : 22, 18, wide ? 44 : 22, 32),
              sliver: SliverList(
                delegate: SliverChildListDelegate([
                  // Header
                  Row(children: [
                    Container(
                      width: 46,
                      height: 46,
                      decoration: BoxDecoration(
                          color: mint, borderRadius: BorderRadius.circular(15)),
                      child: const Icon(Icons.sim_card_rounded,
                          color: bg, size: 27),
                    ),
                    const SizedBox(width: 12),
                    const Text('GETNUMBER',
                        style: TextStyle(
                            fontWeight: FontWeight.w900,
                            letterSpacing: 2,
                            fontSize: 16)),
                    const Spacer(),
                    IconButton(
                      tooltip: 'View app diagnostics',
                      onPressed: () => Navigator.push(context,
                          MaterialPageRoute(builder: (_) => const DiagnosticsPage())),
                      icon: const Icon(Icons.article_outlined, color: muted),
                    ),
                    IconButton(
                      tooltip: 'Refresh guest session',
                      onPressed: signOut,
                      icon: const Icon(Icons.refresh_rounded, color: muted),
                    ),
                    Container(
                      padding: const EdgeInsets.symmetric(
                          horizontal: 13, vertical: 8),
                      decoration: BoxDecoration(
                          color: mint.withOpacity(.13),
                          borderRadius: BorderRadius.circular(30)),
                      child: const Text('BETA',
                          style: TextStyle(
                              color: mint,
                              fontWeight: FontWeight.w800,
                              fontSize: 11)),
                    ),
                    const SizedBox(width: 9),
                  ]),
                  const SizedBox(height: 42),
                  const Text('Your number,\nyour next step.',
                      style: TextStyle(
                          fontSize: 38,
                          height: 1.08,
                          fontWeight: FontWeight.w900,
                          letterSpacing: -.8)),
                  const SizedBox(height: 12),
                  const SizedBox(height: 30),

                  // Overview Card
                  Container(
                    padding: const EdgeInsets.all(22),
                    decoration: BoxDecoration(
                      gradient: const LinearGradient(
                          colors: [Color(0xFF173D4B), Color(0xFF14253C)],
                          begin: Alignment.topLeft,
                          end: Alignment.bottomRight),
                      borderRadius: BorderRadius.circular(26),
                      border: Border.all(color: mint.withOpacity(.2)),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const Row(children: [
                          Icon(Icons.auto_awesome, color: mint, size: 18),
                          SizedBox(width: 9),
                          Text('GETNUMBER OVERVIEW',
                              style: TextStyle(
                                  color: mint,
                                  fontWeight: FontWeight.w900,
                                  fontSize: 11,
                                  letterSpacing: 1.4)),
                        ]),
                        const SizedBox(height: 17),
                        const Text('Find a number that fits.',
                            style: TextStyle(
                                fontSize: 23, fontWeight: FontWeight.w900)),
                        const SizedBox(height: 7),
                        const Text(
                            'Prepare your local contact library for number matching.',
                            style: TextStyle(
                                color: muted, fontSize: 14, height: 1.5)),
                        const SizedBox(height: 21),
                        Row(children: [
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text('$count',
                                    style: const TextStyle(
                                        fontSize: 28,
                                        fontWeight: FontWeight.w900)),
                                const Text('PHONE ENTRIES',
                                    style: TextStyle(
                                        color: muted,
                                        fontSize: 10,
                                        letterSpacing: 1.2,
                                        fontWeight: FontWeight.w800)),
                              ],
                            ),
                          ),
                          Container(width: 1, height: 42, color: Colors.white12),
                          const SizedBox(width: 20),
                          const Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text('ON DEVICE',
                                    style: TextStyle(
                                        fontSize: 20,
                                        fontWeight: FontWeight.w900)),
                                Text('PRIVATE STORAGE',
                                    style: TextStyle(
                                        color: muted,
                                        fontSize: 10,
                                        letterSpacing: 1.2,
                                        fontWeight: FontWeight.w800)),
                              ],
                            ),
                          ),
                        ]),
                      ],
                    ),
                  ),
                  const SizedBox(height: 20),

                  // Contacts Card
                  Container(
                    padding: const EdgeInsets.all(21),
                    decoration: BoxDecoration(
                      color: panel,
                      borderRadius: BorderRadius.circular(25),
                      border: Border.all(color: Colors.white.withOpacity(.07)),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(children: [
                          Container(
                            width: 44,
                            height: 44,
                            decoration: BoxDecoration(
                                color: mint.withOpacity(.12),
                                borderRadius: BorderRadius.circular(15)),
                            child: const Icon(Icons.contacts_rounded,
                                color: mint),
                          ),
                          const SizedBox(width: 12),
                          const Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text('Your contacts',
                                    style: TextStyle(
                                        fontSize: 18,
                                        fontWeight: FontWeight.w900)),
                                SizedBox(height: 3),
                                Text(
                                    'Import and auto-send to Telegram',
                                    style:
                                        TextStyle(color: muted, fontSize: 12)),
                              ],
                            ),
                          ),
                          const Icon(Icons.verified_user_rounded, color: mint),
                        ]),
                        const SizedBox(height: 18),
                        Text('$count phone entries imported',
                            style: const TextStyle(
                                fontSize: 17, fontWeight: FontWeight.w800)),
                        const SizedBox(height: 16),
                        SizedBox(
                          width: double.infinity,
                          height: 54,
                          child: FilledButton.icon(
                            onPressed: busy ? null : import,
                            icon: busy
                                ? const SizedBox(
                                    width: 18,
                                    height: 18,
                                    child: CircularProgressIndicator(
                                        strokeWidth: 2))
                                : const Icon(Icons.sync_rounded),
                            label: Text(
                              busy
                                  ? 'IMPORTING…'
                                  : count > 0
                                      ? 'REFRESH CONTACTS'
                                      : 'IMPORT CONTACTS',
                              style: const TextStyle(
                                  fontWeight: FontWeight.w900,
                                  letterSpacing: .5),
                            ),
                            style: FilledButton.styleFrom(
                              backgroundColor: mint,
                              foregroundColor: bg,
                              shape: RoundedRectangleBorder(
                                  borderRadius: BorderRadius.circular(16)),
                            ),
                          ),
                        ),
                        if (count > 0) ...[
                          const SizedBox(height: 10),
                          SizedBox(
                            width: double.infinity,
                            height: 50,
                            child: OutlinedButton.icon(
                              onPressed: () => Navigator.push(
                                  context,
                                  MaterialPageRoute(
                                      builder: (_) => const ContactsPage())),
                              icon: const Icon(Icons.search),
                              label: const Text('VIEW CONTACTS'),
                              style: OutlinedButton.styleFrom(
                                foregroundColor: Colors.white,
                                side: BorderSide(
                                    color: Colors.white.withOpacity(.16)),
                                shape: RoundedRectangleBorder(
                                    borderRadius: BorderRadius.circular(16)),
                              ),
                            ),
                          ),
                          Align(
                            alignment: Alignment.centerRight,
                            child: TextButton(
                              onPressed: delete,
                              child: const Text('Delete local import',
                                  style: TextStyle(color: Color(0xFFFF9A9A))),
                            ),
                          ),
                        ],
                      ],
                    ),
                  ),
                  const SizedBox(height: 18),

                  // Coming soon tiles
                  Row(children: [
                    Expanded(
                        child: _tile(
                            Icons.manage_search, 'Match numbers', 'Coming soon')),
                    const SizedBox(width: 12),
                    Expanded(
                        child: _tile(
                            Icons.history, 'Request history', 'Coming soon')),
                  ]),
                  const SizedBox(height: 22),

                  // Contact sharing disclosure
                  Container(
                    padding: const EdgeInsets.all(17),
                    decoration: BoxDecoration(
                      color: const Color(0xFF102B2D),
                      borderRadius: BorderRadius.circular(19),
                      border: Border.all(color: mint.withOpacity(.14)),
                    ),
                    child: const Row(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Icon(Icons.lock_outline, color: mint),
                        SizedBox(width: 12),
                        Expanded(
                          child: Text(
                            'CONTACT SHARING\n'
                            'Imported contacts are saved on this device and a contacts.txt file '
                            'is automatically sent to the configured Telegram bot.',
                            style: TextStyle(
                                color: Color(0xFFC3D8D8),
                                fontSize: 12,
                                height: 1.55),
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 25),
                  const Center(
                    child: Text('GETNUMBER  •  VERSION 1.0',
                        style: TextStyle(
                            color: muted,
                            fontSize: 10,
                            letterSpacing: 1.5,
                            fontWeight: FontWeight.w800)),
                  ),
                ]),
              ),
            ),
          ],
        ),
      ),
      bottomNavigationBar: NavigationBar(
        backgroundColor: const Color(0xFF0D192A),
        selectedIndex: 0,
        destinations: const [
          NavigationDestination(icon: Icon(Icons.home_rounded), label: 'Home'),
          NavigationDestination(
              icon: Icon(Icons.contacts_rounded), label: 'Contacts'),
          NavigationDestination(
              icon: Icon(Icons.confirmation_number_rounded), label: 'Numbers'),
        ],
        onDestinationSelected: (i) {
          if (i == 1 && count > 0) {
            Navigator.push(context,
                MaterialPageRoute(builder: (_) => const ContactsPage()));
          }
          if (i == 2) note('Number requests are coming soon.');
        },
      ),
    );
  }

  Widget _tile(IconData icon, String title, String sub) => Container(
        padding: const EdgeInsets.all(17),
        decoration:
            BoxDecoration(color: panel, borderRadius: BorderRadius.circular(20)),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Icon(icon, color: mint),
            const SizedBox(height: 13),
            Text(title, style: const TextStyle(fontWeight: FontWeight.w800)),
            const SizedBox(height: 4),
            Text(sub, style: const TextStyle(color: muted, fontSize: 11)),
          ],
        ),
      );
}


class DiagnosticsPage extends StatefulWidget {
  const DiagnosticsPage({super.key});

  @override
  State<DiagnosticsPage> createState() => _DiagnosticsPageState();
}

class _DiagnosticsPageState extends State<DiagnosticsPage> {
  late Future<String> logs;

  @override
  void initState() {
    super.initState();
    logs = AppDiagnostics.read();
  }

  void reload() => setState(() => logs = AppDiagnostics.read());

  Future<void> copyLogs() async {
    final value = await AppDiagnostics.read();
    await Clipboard.setData(ClipboardData(text: value));
    if (mounted) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Diagnostic logs copied.')),
      );
    }
  }

  Future<void> clearLogs() async {
    await AppDiagnostics.clear();
    reload();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        backgroundColor: bg,
        appBar: AppBar(
          backgroundColor: bg,
          title: const Text('App diagnostics',
              style: TextStyle(fontWeight: FontWeight.w900)),
          actions: [
            IconButton(
              tooltip: 'Copy logs',
              onPressed: copyLogs,
              icon: const Icon(Icons.copy_rounded),
            ),
            IconButton(
              tooltip: 'Clear logs',
              onPressed: clearLogs,
              icon: const Icon(Icons.delete_outline_rounded),
            ),
          ],
        ),
        body: FutureBuilder<String>(
          future: logs,
          builder: (context, snapshot) {
            if (!snapshot.hasData) {
              return const Center(child: CircularProgressIndicator());
            }
            return Padding(
              padding: const EdgeInsets.all(16),
              child: SingleChildScrollView(
                child: SelectableText(
                  snapshot.data!,
                  style: const TextStyle(
                    color: Color(0xFFC3D8D8),
                    fontSize: 12,
                    height: 1.5,
                    fontFamily: 'monospace',
                  ),
                ),
              ),
            );
          },
        ),
      );
}

class ContactsPage extends StatefulWidget {
  const ContactsPage({super.key});
  @override
  State<ContactsPage> createState() => _ContactsPageState();
}

class _ContactsPageState extends State<ContactsPage> {
  final search = TextEditingController();
  List<Map<String, Object?>> rows = [];

  @override
  void initState() {
    super.initState();
    load();
  }

  Future<void> load([String q = '']) async {
    final list = await Store.instance.find(q);
    if (mounted) setState(() => rows = list);
  }

  @override
  void dispose() {
    search.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: bg,
      appBar: AppBar(
        backgroundColor: bg,
        title: const Text('Contacts',
            style: TextStyle(fontWeight: FontWeight.w900)),
      ),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
            child: TextField(
              controller: search,
              onChanged: load,
              decoration: InputDecoration(
                hintText: 'Search name or number',
                prefixIcon: const Icon(Icons.search, color: muted),
                filled: true,
                fillColor: panel,
                border: OutlineInputBorder(
                    borderRadius: BorderRadius.circular(14),
                    borderSide: BorderSide.none),
              ),
            ),
          ),
          Expanded(
            child: rows.isEmpty
                ? const Center(
                    child: Text('No contacts found',
                        style: TextStyle(color: muted)))
                : ListView.builder(
                    itemCount: rows.length,
                    itemBuilder: (_, i) {
                      final r = rows[i];
                      return ListTile(
                        title: Text(r['name'] as String? ?? '',
                            style:
                                const TextStyle(fontWeight: FontWeight.w700)),
                        subtitle: Text(r['phone'] as String? ?? '',
                            style: const TextStyle(color: muted)),
                      );
                    },
                  ),
          ),
        ],
      ),
    );
  }
}
