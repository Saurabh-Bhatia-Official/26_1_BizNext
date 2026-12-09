import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:biz_next/core/config/api_config.dart';
import 'package:biz_next/core/constants/app_constants.dart';
import 'package:biz_next/core/database/database_helper.dart';
import 'package:biz_next/core/providers/theme_provider.dart';
import 'package:biz_next/core/services/shortcut_service.dart';
import 'package:biz_next/features/auth/models/user_model.dart';
import 'package:biz_next/features/auth/providers/auth_provider.dart';
import 'package:biz_next/features/auth/repositories/auth_repository.dart';
import 'package:biz_next/features/customers/models/customer_model.dart';
import 'package:biz_next/features/customers/repositories/customer_repository.dart';
import 'package:biz_next/features/customers/services/customer_http_service.dart';
import 'package:biz_next/features/notifications/repositories/notification_repository.dart';
import 'package:biz_next/features/settings/screens/profile_screen.dart';
import 'package:biz_next/features/suppliers/models/supplier_model.dart';
import 'package:biz_next/features/suppliers/providers/supplier_provider.dart';
import 'package:biz_next/features/suppliers/repositories/supplier_repository.dart';
import 'package:biz_next/features/suppliers/screens/add_edit_supplier_screen.dart';
import 'package:biz_next/features/suppliers/services/supplier_http_service.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

class _TestDatabaseHelper implements DatabaseHelper {
  final Database db;
  _TestDatabaseHelper(this.db);

  @override
  Future<Database> get database async => db;

  @override
  Future<int?> getActiveBusinessId() async => 1;

  @override
  void notify(String table) {}

  @override
  Future<int> insert(String table, Map<String, dynamic> data) async {
    return await db.insert(table, data, conflictAlgorithm: ConflictAlgorithm.replace);
  }

  @override
  Future<int> upsertLocalRecord(
    String table,
    Map<String, dynamic> data, {
    bool notifyListeners = true,
  }) async {
    return await db.insert(table, data, conflictAlgorithm: ConflictAlgorithm.replace);
  }

  @override
  Future<int> update(String table, Map<String, dynamic> data, int id) async {
    return await db.update(table, data, where: 'id = ?', whereArgs: [id]);
  }

  @override
  Future<int> delete(String table, int id) async {
    return await db.delete(table, where: 'id = ?', whereArgs: [id]);
  }

  @override
  Future<List<Map<String, dynamic>>> queryAll(
    String table, {
    String? where,
    List<dynamic>? whereArgs,
    String? orderBy,
    int? limit,
    int? offset,
  }) async {
    return await db.query(
      table,
      where: where,
      whereArgs: whereArgs,
      orderBy: orderBy,
      limit: limit,
      offset: offset,
    );
  }

  @override
  Future<List<Map<String, dynamic>>> rawQuery(String sql, [List<dynamic>? args]) async {
    return await db.rawQuery(sql, args);
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

class _FakeSupplierRepository extends SupplierRepository {
  final List<SupplierModel> saved = [];
  bool shouldFail = false;
  String failureMessage = 'Simulated API failure';
  Completer<void>? pendingGate;

  _FakeSupplierRepository() : super(enableRemoteApi: false);

  @override
  Future<bool> isPhoneNumberTaken(
    String phone,
    int businessId, {
    int? excludeSupplierId,
  }) async {
    final normalized = SupplierRepository.normalizePhone(phone);
    if (normalized.isEmpty) return false;
    return saved.any((s) =>
        s.businessId == businessId &&
        (excludeSupplierId == null || s.id != excludeSupplierId) &&
        SupplierRepository.normalizePhone(s.phone) == normalized);
  }

  @override
  Future<int> insertSupplier(SupplierModel supplier) async {
    if (pendingGate != null) {
      await pendingGate!.future;
    }
    if (shouldFail) {
      throw SupplierHttpException(failureMessage, 409);
    }
    final nextId = saved.length + 1;
    saved.add(supplier.copyWith(id: nextId));
    return nextId;
  }

  @override
  Future<int> updateSupplier(SupplierModel supplier) async {
    if (pendingGate != null) {
      await pendingGate!.future;
    }
    if (shouldFail) {
      throw SupplierHttpException(failureMessage, 409);
    }
    return supplier.id ?? 1;
  }
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUpAll(() {
    sqfliteFfiInit();
    databaseFactory = databaseFactoryFfi;
  });

  group('Shared API Config & MockDatabase Fixes', () {
    test('ApiConfig targets port 8082 by default instead of 8000 or 8080', () {
      expect(ApiConfig.baseUrl, 'http://localhost:8082');
      expect(ApiConfig.customersBaseUrl, 'http://localhost:8082/api/customers');
      expect(ApiConfig.suppliersBaseUrl, 'http://localhost:8082/api/suppliers');
    });

    test('MockDatabase insert auto-assigns id when null, filters customer phones accurately, and handles notifications', () async {
      SharedPreferences.setMockInitialValues({});
      MockDatabase.resetMockCache();
      final mockDb = MockDatabase();

      // Seed existing customer with id: null (simulating CustomerModel.toMap() on create)
      final existingCustomer = CustomerModel(
        businessId: 1,
        name: 'Existing Customer',
        phone: '9876543210',
      );
      final id1 = await mockDb.insert(AppConstants.tblCustomers, existingCustomer.toMap());
      expect(id1, 1);

      // Fresh mobile '7878787878' must NOT trigger false duplicate match
      final freshCheck = await mockDb.rawQuery(
        'SELECT id FROM ${AppConstants.tblCustomers} WHERE business_id = ? AND phone = ? AND (? IS NULL OR id != ?) LIMIT 1',
        [1, '7878787878', null, null],
      );
      expect(freshCheck, isEmpty);

      // Duplicate mobile '9876543210' MUST match when excludeId is null
      final dupCheck = await mockDb.rawQuery(
        'SELECT id FROM ${AppConstants.tblCustomers} WHERE business_id = ? AND phone = ? AND (? IS NULL OR id != ?) LIMIT 1',
        [1, '9876543210', null, null],
      );
      expect(dupCheck.length, 1);

      // Updating self with own phone MUST NOT match when excludeId == id1
      final selfCheck = await mockDb.rawQuery(
        'SELECT id FROM ${AppConstants.tblCustomers} WHERE business_id = ? AND phone = ? AND (? IS NULL OR id != ?) LIMIT 1',
        [1, '9876543210', id1, id1],
      );
      expect(selfCheck, isEmpty);

      // SupplierModel(id: null).toMap() inserts cleanly without TypeError
      final supId = await mockDb.insert(
        AppConstants.tblSuppliers,
        SupplierModel(businessId: 1, name: 'Test Supplier').toMap(),
      );
      expect(supId, 1);

      // Querying with literal is_active = 1 alongside business_id = ? works properly
      final activeSuppliers = await mockDb.query(
        AppConstants.tblSuppliers,
        where: 'business_id = ? AND is_active = 1',
        whereArgs: [1],
        orderBy: 'name ASC',
      );
      expect(activeSuppliers.length, 1);

      // Notifications COUNT(*) returns count 0 instead of throwing StateError on MockDatabase
      final unreadRes = await mockDb.rawQuery(
        'SELECT COUNT(*) as count FROM ${AppConstants.tblNotifications} WHERE business_id = ? AND is_read = 0',
        [1],
      );
      expect(unreadRes, isNotEmpty);
      expect((unreadRes.first['count'] as num).toInt(), 0);
    });
  });

  group('Customer Duplicate Mobile & Backend Sync Tests', () {
    late Database db;
    late _TestDatabaseHelper dbHelper;

    setUp(() async {
      db = await openDatabase(
        inMemoryDatabasePath,
        version: 1,
        onCreate: (db, version) async {
          await db.execute('''
            CREATE TABLE ${AppConstants.tblCustomers} (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              business_id INTEGER NOT NULL DEFAULT 1,
              name TEXT NOT NULL,
              phone TEXT,
              email TEXT,
              address TEXT,
              gst_number TEXT,
              customer_type_id INTEGER,
              balance REAL NOT NULL DEFAULT 0,
              loyalty_points REAL NOT NULL DEFAULT 0,
              created_at TEXT NOT NULL
            )
          ''');
          await db.execute('''
            CREATE TABLE ${AppConstants.tblCustomerTypes} (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              business_id INTEGER NOT NULL DEFAULT 1,
              name TEXT NOT NULL
            )
          ''');
          await db.execute('''
            CREATE TABLE ${AppConstants.tblNotifications} (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              business_id INTEGER NOT NULL DEFAULT 1,
              title TEXT NOT NULL,
              message TEXT NOT NULL,
              type TEXT NOT NULL DEFAULT 'system',
              priority TEXT NOT NULL DEFAULT 'medium',
              is_read INTEGER NOT NULL DEFAULT 0,
              action_type TEXT,
              action_data TEXT,
              timestamp TEXT NOT NULL,
              created_at TEXT NOT NULL
            )
          ''');
          await db.execute('''
            CREATE TABLE ${AppConstants.tblProducts} (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              business_id INTEGER NOT NULL DEFAULT 1,
              name TEXT NOT NULL,
              stock REAL NOT NULL DEFAULT 0,
              min_stock REAL NOT NULL DEFAULT 5,
              unit TEXT NOT NULL DEFAULT 'pcs',
              is_active INTEGER NOT NULL DEFAULT 1
            )
          ''');
        },
      );
      dbHelper = _TestDatabaseHelper(db);
    });

    tearDown(() async {
      await db.close();
    });

    test('Customer create, duplicate reject, self-update, cross-customer conflict, and DB storage', () async {
      final repo = CustomerRepository(dbHelper: dbHelper, enableRemoteApi: false);

      // Seed another customer in biz 1
      await repo.insertCustomer(CustomerModel(
        businessId: 1,
        name: 'Existing Alpha',
        phone: '9876-543-210',
      ));

      // 1. Create a customer using fresh mobile 7878787878
      expect(await repo.isPhoneNumberTaken('7878787878', 1), isFalse);
      final demoId = await repo.insertCustomer(CustomerModel(
        businessId: 1,
        name: 'demo',
        phone: '7878787878',
        email: 'demo@example.com',
        address: 'pune',
        gstNumber: '22AAAAA0000A1Z5',
        balance: 100,
      ));
      expect(demoId, greaterThan(0));

      // 2. Duplicate number detection (raw & formatted) in same business; different business allowed
      expect(await repo.isPhoneNumberTaken('7878787878', 1), isTrue);
      expect(await repo.isPhoneNumberTaken('7878-787-878', 1), isTrue);
      expect(await repo.isPhoneNumberTaken('7878787878', 2), isFalse);

      // 3. Update existing customer without changing number
      expect(await repo.isPhoneNumberTaken('7878787878', 1, excludeCustomerId: demoId), isFalse);
      await repo.updateCustomer(CustomerModel(
        id: demoId,
        businessId: 1,
        name: 'demo updated',
        phone: '7878787878',
        email: 'demo@example.com',
        address: 'pune',
        gstNumber: '22AAAAA0000A1Z5',
        balance: 150,
      ));

      // 4. Update using another customer's number must flag taken
      expect(await repo.isPhoneNumberTaken('9876543210', 1, excludeCustomerId: demoId), isTrue);

      // 5. Verify DB record persisted properly
      final saved = await repo.getCustomerById(demoId, businessId: 1);
      expect(saved, isNotNull);
      expect(saved!.name, 'demo updated');
      expect(saved.phone, '7878787878');
      expect(saved.balance, 150);
    });

    test('CustomerRepository mirrors backend HTTP 201 and propagates 409/400 errors', () async {
      final mockClient = MockClient((req) async {
        expect(req.url.toString(), 'http://localhost:8082/api/customers');
        final body = jsonDecode(req.body) as Map<String, dynamic>;
        if (body['phone'] == '9999999999') {
          return http.Response(
            jsonEncode({'message': 'A customer with this mobile number already exists for this business.'}),
            409,
          );
        }
        return http.Response(
          jsonEncode({
            'id': 501,
            'businessId': body['businessId'],
            'name': body['name'],
            'phone': body['phone'],
            'email': body['email'],
            'address': body['address'],
            'gstNumber': body['gstNumber'],
            'balance': body['balance'],
            'loyaltyPoints': 0.0,
            'createdAt': '2026-12-04T10:00:00',
          }),
          201,
        );
      });

      final repo = CustomerRepository(
        dbHelper: dbHelper,
        enableRemoteApi: true,
        httpClient: mockClient,
      );

      final createdId = await repo.insertCustomer(CustomerModel(
        businessId: 1,
        name: 'demo',
        phone: '7878787878',
        email: 'demo@example.com',
        address: 'pune',
        gstNumber: '22AAAAA0000A1Z5',
        balance: 100,
      ));
      expect(createdId, 501);

      final cached = await repo.getCustomerById(501, businessId: 1);
      expect(cached, isNotNull);
      expect(cached!.name, 'demo');

      await expectLater(
        repo.insertCustomer(CustomerModel(
          businessId: 1,
          name: 'Dup User',
          phone: '9999999999',
        )),
        throwsA(isA<CustomerHttpException>()),
      );
    });

    test('NotificationRepository unread count & smart alert scanner run safely with zero errors', () async {
      SharedPreferences.setMockInitialValues({'welcome_notif_created_biz_1': true});
      final notifRepo = NotificationRepository(dbHelper: dbHelper);
      expect(await notifRepo.getUnreadCount(1), 0);
      expect(await notifRepo.generateSmartAlerts(1), 0);
    });
  });

  group('Supplier Repository, HTTP Integration & Business Rules Tests', () {
    late Database db;
    late _TestDatabaseHelper dbHelper;

    setUp(() async {
      db = await openDatabase(
        inMemoryDatabasePath,
        version: 1,
        onCreate: (db, version) async {
          await db.execute('''
            CREATE TABLE ${AppConstants.tblSuppliers} (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              business_id INTEGER NOT NULL DEFAULT 1,
              name TEXT NOT NULL,
              company_name TEXT,
              gst_number TEXT,
              pan TEXT,
              contact_person TEXT,
              phone TEXT,
              email TEXT,
              address TEXT,
              state TEXT,
              payment_terms TEXT,
              credit_limit REAL NOT NULL DEFAULT 0,
              opening_balance REAL NOT NULL DEFAULT 0,
              balance REAL NOT NULL DEFAULT 0,
              bank_details TEXT,
              notes TEXT,
              is_active INTEGER NOT NULL DEFAULT 1,
              created_at TEXT NOT NULL
            )
          ''');
        },
      );
      dbHelper = _TestDatabaseHelper(db);
    });

    tearDown(() async {
      await db.close();
    });

    test('Register suppliers, allow shared GSTIN/PAN per existing rules, reject duplicate name, verify DB & list', () async {
      final createdPayloads = <Map<String, dynamic>>[];
      var nextRemoteId = 10;

      final mockClient = MockClient((req) async {
        if (req.method == 'POST' && req.url.path == '/api/suppliers') {
          final body = jsonDecode(req.body) as Map<String, dynamic>;
          final name = body['name'].toString().trim().toLowerCase();
          if (createdPayloads.any((s) => s['name'].toString().toLowerCase() == name)) {
            return http.Response(
              jsonEncode({'message': 'A supplier with this name already exists.'}),
              409,
            );
          }
          final created = {
            'id': nextRemoteId++,
            'businessId': body['businessId'],
            'name': body['name'],
            'phone': body['phone'],
            'email': body['email'],
            'address': body['address'],
            'gstNumber': body['gstNumber'],
            'balance': body['balance'],
            'active': true,
            'createdAt': '2026-12-04T11:00:00',
          };
          createdPayloads.add(created);
          return http.Response(jsonEncode(created), 201);
        }
        if (req.method == 'GET' && req.url.path == '/api/suppliers') {
          return http.Response(jsonEncode(createdPayloads), 200);
        }
        return http.Response('{}', 404);
      });

      final repo = SupplierRepository(
        dbHelper: dbHelper,
        enableRemoteApi: true,
        httpClient: mockClient,
      );

      // 1. Register new supplier with full details including GST & PAN
      final s1Id = await repo.insertSupplier(SupplierModel(
        businessId: 1,
        name: 'Metro Distributors',
        companyName: 'Metro Distributors Pvt Ltd',
        phone: '9876543210',
        email: 'orders@metro.com',
        address: 'Sector 10, Pune',
        gstNumber: '27AABCU9603R1ZM',
        pan: 'AABCU9603R',
        balance: 500,
        openingBalance: 500,
      ));
      expect(s1Id, 10);

      // 2. Register second distinct supplier even sharing same parent GSTIN/PAN (existing business rule)
      final s2Id = await repo.insertSupplier(SupplierModel(
        businessId: 1,
        name: 'Metro Branch West',
        phone: '9876543211',
        gstNumber: '27AABCU9603R1ZM',
        pan: 'AABCU9603R',
      ));
      expect(s2Id, 11);

      // 3. Duplicate supplier name in same business must fail with 409 Conflict
      await expectLater(
        repo.insertSupplier(SupplierModel(businessId: 1, name: 'metro distributors')),
        throwsA(isA<SupplierHttpException>()),
      );

      // 4. Verify list & local DB preserve both suppliers and local metadata
      final list = await repo.getSuppliers(1);
      expect(list.length, 2);
      final fetched1 = list.firstWhere((s) => s.id == 10);
      expect(fetched1.name, 'Metro Distributors');
      expect(fetched1.pan, 'AABCU9603R');
      expect(fetched1.gstNumber, '27AABCU9603R1ZM');

      // 5. Duplicate supplier phone number rejected with "Mobile number already exists."
      expect(await repo.isPhoneNumberTaken('9876543210', 1), isTrue);
      await expectLater(
        repo.insertSupplier(SupplierModel(
          businessId: 1,
          name: 'Different Name Same Phone',
          phone: '9876543210',
        )),
        throwsA(isA<SupplierHttpException>().having(
          (e) => e.message,
          'message',
          'Mobile number already exists.',
        )),
      );

      // 6. Retaining own phone on edit succeeds; taking another supplier's phone fails
      expect(await repo.isPhoneNumberTaken('9876543210', 1, excludeSupplierId: 10), isFalse);
      expect(await repo.isPhoneNumberTaken('9876543211', 1, excludeSupplierId: 10), isTrue);
    });

    test('Offline fallback saves Supplier locally when backend is unreachable', () async {
      final unreachableClient = MockClient((_) async => throw const SocketException('Connection refused'));
      final repo = SupplierRepository(
        dbHelper: dbHelper,
        enableRemoteApi: true,
        httpClient: unreachableClient,
      );

      final localId = await repo.insertSupplier(SupplierModel(
        businessId: 1,
        name: 'Offline Vendor',
        phone: '9876543210',
      ));
      expect(localId, greaterThan(0));

      final saved = await repo.getSupplierById(localId, 1);
      expect(saved, isNotNull);
      expect(saved!.name, 'Offline Vendor');
    });
  });

  group('AddEditSupplierScreen UI, Validation, Double-Submit & Ctrl+S Tests', () {
    testWidgets('Missing required fields block submission and show validation message', (tester) async {
      SharedPreferences.setMockInitialValues({});
      final prefs = await SharedPreferences.getInstance();
      final fakeRepo = _FakeSupplierRepository();

      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            sharedPreferencesProvider.overrideWithValue(prefs),
            activeBusinessIdProvider.overrideWith((ref) => 1),
            supplierRepositoryProvider.overrideWithValue(fakeRepo),
          ],
          child: const MaterialApp(home: AddEditSupplierScreen()),
        ),
      );
      await tester.pumpAndSettle();

      await tester.ensureVisible(find.textContaining('Register Supplier'));
      await tester.tap(find.textContaining('Register Supplier'));
      await tester.pumpAndSettle();

      expect(find.text('Supplier name is required'), findsOneWidget);
      expect(fakeRepo.saved, isEmpty);
    });

    testWidgets('Register Supplier button saves valid data, shows loading spinner, and prevents double-submit', (tester) async {
      SharedPreferences.setMockInitialValues({});
      final prefs = await SharedPreferences.getInstance();
      final fakeRepo = _FakeSupplierRepository()..pendingGate = Completer<void>();

      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            sharedPreferencesProvider.overrideWithValue(prefs),
            activeBusinessIdProvider.overrideWith((ref) => 1),
            supplierRepositoryProvider.overrideWithValue(fakeRepo),
          ],
          child: const MaterialApp(home: AddEditSupplierScreen()),
        ),
      );
      await tester.pumpAndSettle();

      await tester.enterText(
        find.widgetWithText(TextFormField, 'Supplier Display Name *'),
        'Shree Ganesh Traders',
      );
      await tester.enterText(
        find.widgetWithText(TextFormField, 'Phone / Mobile'),
        '9876543210',
      );

      final submitBtnFinder = find.byType(ElevatedButton);
      await tester.ensureVisible(submitBtnFinder);
      await tester.tap(submitBtnFinder);
      await tester.pump();

      // Loading indicator active and button disabled
      expect(find.byType(CircularProgressIndicator), findsOneWidget);
      expect(tester.widget<ElevatedButton>(submitBtnFinder).onPressed, isNull);

      // Tapping again while loading does not submit a second request
      await tester.tap(submitBtnFinder, warnIfMissed: false);
      await tester.pump();

      fakeRepo.pendingGate!.complete();
      await tester.pumpAndSettle();

      expect(fakeRepo.saved.length, 1);
      expect(fakeRepo.saved.first.name, 'Shree Ganesh Traders');

      // Drain AppAlert 4s auto-dismiss timer before test teardown.
      await tester.pump(const Duration(seconds: 5));
    });

    testWidgets('Register Supplier displays error message cleanly when API rejects request', (tester) async {
      SharedPreferences.setMockInitialValues({});
      final prefs = await SharedPreferences.getInstance();
      final fakeRepo = _FakeSupplierRepository()
        ..shouldFail = true
        ..failureMessage = 'A supplier with this name already exists.';

      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            sharedPreferencesProvider.overrideWithValue(prefs),
            activeBusinessIdProvider.overrideWith((ref) => 1),
            supplierRepositoryProvider.overrideWithValue(fakeRepo),
          ],
          child: const MaterialApp(home: AddEditSupplierScreen()),
        ),
      );
      await tester.pumpAndSettle();

      await tester.enterText(
        find.widgetWithText(TextFormField, 'Supplier Display Name *'),
        'Duplicate Vendor',
      );
      await tester.ensureVisible(find.byType(ElevatedButton));
      await tester.tap(find.byType(ElevatedButton));
      await tester.pumpAndSettle();

      expect(find.text('A supplier with this name already exists.'), findsOneWidget);
      expect(find.byType(AddEditSupplierScreen), findsOneWidget);

      await tester.pump(const Duration(seconds: 5));
    });

    testWidgets('Ctrl+S keyboard shortcut triggers supplier registration', (tester) async {
      SharedPreferences.setMockInitialValues({});
      final prefs = await SharedPreferences.getInstance();
      final fakeRepo = _FakeSupplierRepository();

      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            sharedPreferencesProvider.overrideWithValue(prefs),
            activeBusinessIdProvider.overrideWith((ref) => 1),
            supplierRepositoryProvider.overrideWithValue(fakeRepo),
          ],
          child: const ShortcutListener(
            child: MaterialApp(home: AddEditSupplierScreen()),
          ),
        ),
      );
      await tester.pumpAndSettle();

      await tester.enterText(
        find.widgetWithText(TextFormField, 'Supplier Display Name *'),
        'Shortcut Vendor',
      );
      await tester.pump();

      await tester.sendKeyDownEvent(LogicalKeyboardKey.controlLeft);
      await tester.sendKeyDownEvent(LogicalKeyboardKey.keyS);
      await tester.sendKeyUpEvent(LogicalKeyboardKey.keyS);
      await tester.sendKeyUpEvent(LogicalKeyboardKey.controlLeft);
      await tester.pumpAndSettle();

      expect(fakeRepo.saved.length, 1);
      expect(fakeRepo.saved.first.name, 'Shortcut Vendor');

      await tester.pump(const Duration(seconds: 5));
    });

    testWidgets('Supplier numeric validation preserved and duplicate phone rejected before saving', (tester) async {
      SharedPreferences.setMockInitialValues({});
      final prefs = await SharedPreferences.getInstance();
      final fakeRepo = _FakeSupplierRepository()
        ..saved.add(SupplierModel(
          id: 99,
          businessId: 1,
          name: 'Existing Phone Vendor',
          phone: '9876543210',
        ));

      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            sharedPreferencesProvider.overrideWithValue(prefs),
            activeBusinessIdProvider.overrideWith((ref) => 1),
            supplierRepositoryProvider.overrideWithValue(fakeRepo),
          ],
          child: const MaterialApp(home: AddEditSupplierScreen()),
        ),
      );
      await tester.pumpAndSettle();

      await tester.enterText(
        find.widgetWithText(TextFormField, 'Supplier Display Name *'),
        'New Vendor',
      );

      // Existing numeric/length validation rejects non-10-digit input
      await tester.enterText(
        find.widgetWithText(TextFormField, 'Phone / Mobile'),
        '12345',
      );
      await tester.ensureVisible(find.byType(ElevatedButton));
      await tester.tap(find.byType(ElevatedButton));
      await tester.pumpAndSettle();
      expect(find.text('Enter a valid 10-digit mobile number'), findsOneWidget);

      // Duplicate phone rejected before save with "Mobile number already exists."
      await tester.enterText(
        find.widgetWithText(TextFormField, 'Phone / Mobile'),
        '9876543210',
      );
      await tester.ensureVisible(find.byType(ElevatedButton));
      await tester.tap(find.byType(ElevatedButton));
      await tester.pumpAndSettle();

      expect(find.text('Mobile number already exists.'), findsWidgets);
      expect(fakeRepo.saved.length, 1);

      await tester.pump(const Duration(seconds: 5));
    });
  });

  group('My Profile Email Format Validation Tests', () {
    test('AuthRepository.validateEmail rejects empty and invalid formats and accepts valid emails without duplicate checks', () {
      expect(AuthRepository.validateEmail(''), 'Please enter a valid email address.');
      expect(AuthRepository.validateEmail('   '), 'Please enter a valid email address.');
      expect(AuthRepository.validateEmail('amrutgmail.com'), 'Please enter a valid email address.');
      expect(AuthRepository.validateEmail('amrut@gmail'), 'Please enter a valid email address.');
      expect(AuthRepository.validateEmail('amrut@.com'), 'Please enter a valid email address.');
      expect(AuthRepository.validateEmail('amrut@gmail.com'), isNull);
    });

    testWidgets('My Profile Edit Email rejects empty/amrutgmail.com/invalid emails and saves valid email', (tester) async {
      SharedPreferences.setMockInitialValues({});
      final prefs = await SharedPreferences.getInstance();
      final user = UserModel(
        id: 1,
        username: 'amrut',
        passwordHash: 'hash',
        fullName: 'Amrut',
        email: 'amrut@old.com',
        role: 'owner',
      );
      final otherUser = UserModel(
        id: 2,
        username: 'other',
        passwordHash: 'hash',
        fullName: 'Other User',
        email: 'shared@gmail.com',
        role: 'staff',
      );

      final authRepo = _InMemoryAuthRepository([user, otherUser]);
      final authNotifier = AuthNotifier(authRepo, prefs);
      authNotifier.state = AuthState(status: AuthStatus.authenticated, user: user);

      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            sharedPreferencesProvider.overrideWithValue(prefs),
            authProvider.overrideWith((ref) => authNotifier),
          ],
          child: const MaterialApp(home: ProfileScreen()),
        ),
      );
      await tester.pumpAndSettle();

      // Open Edit Email dialog
      await tester.tap(find.text('Email Address'));
      await tester.pumpAndSettle();
      expect(find.text('Edit Email'), findsOneWidget);

      // 1. Reject incorrect format amrutgmail.com
      await tester.enterText(find.byType(TextFormField), 'amrutgmail.com');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('Please enter a valid email address.'), findsOneWidget);
      expect(find.text('Edit Email'), findsOneWidget);
      expect(authNotifier.state.user?.email, 'amrut@old.com');

      // 2. Reject empty email
      await tester.enterText(find.byType(TextFormField), '   ');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('Please enter a valid email address.'), findsOneWidget);
      expect(find.text('Edit Email'), findsOneWidget);

      // 3. Reject invalid structure without TLD
      await tester.enterText(find.byType(TextFormField), 'amrut@gmail');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('Please enter a valid email address.'), findsOneWidget);

      // 4. Accept valid email even if another user uses the same email (no duplicate email validation)
      await tester.enterText(find.byType(TextFormField), 'shared@gmail.com');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('Edit Email'), findsNothing);
      expect(authNotifier.state.user?.email, 'shared@gmail.com');
      expect(authRepo.usersById[1]?.email, 'shared@gmail.com');

      await tester.pump(const Duration(seconds: 5));
    });
  });
}

class _InMemoryAuthRepository extends AuthRepository {
  final Map<int, UserModel> usersById;
  _InMemoryAuthRepository(List<UserModel> initial)
      : usersById = {for (final u in initial) u.id!: u};

  @override
  Future<UserModel> updateUser(UserModel user, {bool validateEmail = false}) async {
    final trimmedEmail = user.email?.trim();
    if (validateEmail || (trimmedEmail != null && trimmedEmail.isNotEmpty)) {
      final emailError = AuthRepository.validateEmail(trimmedEmail);
      if (emailError != null) {
        throw FormatException(emailError);
      }
    }
    final sanitized = trimmedEmail != null ? user.copyWith(email: trimmedEmail) : user;
    usersById[sanitized.id!] = sanitized;
    return sanitized;
  }
}
