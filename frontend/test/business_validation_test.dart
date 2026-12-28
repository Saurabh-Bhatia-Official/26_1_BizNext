import 'package:biz_next/core/providers/theme_provider.dart';
import 'package:biz_next/features/auth/models/business_model.dart';
import 'package:biz_next/features/auth/models/user_model.dart';
import 'package:biz_next/features/auth/providers/auth_provider.dart';
import 'package:biz_next/features/auth/repositories/auth_repository.dart';
import 'package:biz_next/features/auth/screens/create_business_screen.dart';
import 'package:biz_next/features/settings/models/app_settings.dart';
import 'package:biz_next/features/settings/providers/settings_provider.dart';
import 'package:biz_next/features/settings/repositories/settings_repository.dart';
import 'package:biz_next/features/settings/screens/settings_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

class _InMemoryBusinessAuthRepository extends AuthRepository {
  final Map<int, BusinessModel> businessesById = {};
  int _nextId = 1;
  int createCalls = 0;
  int updateCalls = 0;

  _InMemoryBusinessAuthRepository([List<BusinessModel> initial = const []]) {
    for (final b in initial) {
      final id = b.id ?? _nextId++;
      businessesById[id] = b.copyWith(id: id);
      if (id >= _nextId) _nextId = id + 1;
    }
  }

  @override
  Future<List<BusinessModel>> getBusinessesForUser(int userId) async {
    return businessesById.values.where((b) => b.ownerId == userId).toList();
  }

  @override
  Future<BusinessModel> createBusiness({
    required BusinessModel business,
    required int userId,
    String role = 'owner',
  }) async {
    final phoneErr = AuthRepository.validateIndianPhone(business.phone);
    if (phoneErr != null) throw FormatException(phoneErr);
    final emailErr = AuthRepository.validateEmail(
      business.email,
      emptyMessage: 'Official email address is required.',
    );
    if (emailErr != null) throw FormatException(emailErr);
    final gstErr = AuthRepository.validateGstin(business.gstNumber);
    if (gstErr != null) throw FormatException(gstErr);

    createCalls++;
    final id = _nextId++;
    final saved = business.copyWith(
      id: id,
      ownerId: userId,
      phone: business.phone!.trim(),
      email: business.email!.trim(),
      gstNumber: AuthRepository.normalizeGstin(business.gstNumber),
    );
    businessesById[id] = saved;
    return saved;
  }

  @override
  Future<BusinessModel> updateBusiness(
    BusinessModel business, {
    bool validatePhone = true,
    bool validateEmail = true,
    bool validateGst = true,
  }) async {
    final rawPhone = business.phone ?? '';
    if (validatePhone) {
      final phoneErr = AuthRepository.validateIndianPhone(rawPhone);
      if (phoneErr != null) throw FormatException(phoneErr);
    }
    final rawEmail = business.email ?? '';
    if (validateEmail) {
      final emailErr = AuthRepository.validateEmail(
        rawEmail,
        emptyMessage: 'Official email address is required.',
      );
      if (emailErr != null) throw FormatException(emailErr);
    }
    final rawGst = business.gstNumber ?? '';
    if (validateGst) {
      final gstErr = AuthRepository.validateGstin(rawGst);
      if (gstErr != null) throw FormatException(gstErr);
    }

    updateCalls++;
    final sanitized = business.copyWith(
      phone: rawPhone.trim().isEmpty ? business.phone : rawPhone.trim(),
      email: rawEmail.trim().isEmpty ? business.email : rawEmail.trim(),
      gstNumber: rawGst.trim().isEmpty
          ? business.gstNumber
          : AuthRepository.normalizeGstin(rawGst),
    );
    businessesById[sanitized.id!] = sanitized;
    return sanitized;
  }
}

class _FakeSettingsRepository extends SettingsRepository {
  @override
  Future<AppFeatureSettings> getSettings(int businessId) async =>
      AppFeatureSettings();

  @override
  Future<void> updateSetting(int businessId, String key, String value) async {}
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const validGst = '27AAPFU0939F1ZV';
  const validPhone = '9876543210';
  const validEmail = 'billing@company.com';

  group('Unit Tests: Phone, Email, and GSTIN Validators', () {
    test('Phone validation enforces 10-digit Indian mobile starting with 6-9 without spaces/alphabets/special chars', () {
      expect(AuthRepository.validateIndianPhone(''), 'Phone number is required.');
      expect(AuthRepository.validateIndianPhone('   '), 'Phone number is required.');
      expect(AuthRepository.validateIndianPhone('98765abcde'), isNotNull);
      expect(AuthRepository.validateIndianPhone('abcdefghij'), isNotNull);
      expect(AuthRepository.validateIndianPhone('98765 43210'), isNotNull);
      expect(AuthRepository.validateIndianPhone(' 9876543210'), isNotNull);
      expect(AuthRepository.validateIndianPhone('+919876543210'), isNotNull);
      expect(AuthRepository.validateIndianPhone('98765-43210'), isNotNull);
      expect(AuthRepository.validateIndianPhone('987654321'), isNotNull);
      expect(AuthRepository.validateIndianPhone('98765432101'), isNotNull);
      expect(AuthRepository.validateIndianPhone('5876543210'), isNotNull);
      expect(AuthRepository.validateIndianPhone('0123456789'), isNotNull);

      expect(AuthRepository.validateIndianPhone('6000000000'), isNull);
      expect(AuthRepository.validateIndianPhone('7123456789'), isNull);
      expect(AuthRepository.validateIndianPhone('8987654321'), isNull);
      expect(AuthRepository.validateIndianPhone('9876543210'), isNull);
    });

    test('Email validation enforces mandatory valid email format', () {
      expect(
        AuthRepository.validateEmail('', emptyMessage: 'Official email address is required.'),
        'Official email address is required.',
      );
      expect(AuthRepository.validateEmail('abc@'), isNotNull);
      expect(AuthRepository.validateEmail('abc.com'), isNotNull);
      expect(AuthRepository.validateEmail('abc@gmail'), isNotNull);
      expect(AuthRepository.validateEmail('abc@gmail.com'), isNull);
      expect(AuthRepository.validateEmail(validEmail), isNull);
    });

    test('GSTIN validation enforces 15 chars, state code, PAN, entity, Z, and checksum', () {
      // Empty / whitespace
      expect(AuthRepository.validateGstin(''), 'GST number is required.');
      expect(AuthRepository.validateGstin('   '), 'GST number is required.');

      // Fewer or more than 15 characters
      expect(AuthRepository.validateGstin('27AAPFU0939F1Z'), 'GST number must be exactly 15 characters.');
      expect(AuthRepository.validateGstin('27AAPFU0939F1ZV1'), 'GST number must be exactly 15 characters.');

      // Invalid state codes
      expect(AuthRepository.validateGstin('00AAPFU0939F1ZV'), 'GSTIN contains an invalid Indian state code.');
      expect(AuthRepository.validateGstin('45AAPFU0939F1ZV'), 'GSTIN contains an invalid Indian state code.');

      // Incorrect PAN / entity / default character positions
      expect(AuthRepository.validateGstin('27123450939F1ZV'), isNotNull);
      expect(AuthRepository.validateGstin('27AAPFU0939F0ZV'), isNotNull);
      expect(AuthRepository.validateGstin('27AAPFU0939F1A5'), isNotNull);

      // Incorrect checksums (including 29AAACB1234C1Z5 whose computed check digit is B)
      expect(AuthRepository.validateGstin('27AAPFU0939F1Z0'), 'GSTIN checksum is invalid. Please check the number.');
      expect(AuthRepository.validateGstin('29AAACB1234C1Z5'), 'GSTIN checksum is invalid. Please check the number.');

      // Valid GSTINs across multiple Indian states
      expect(AuthRepository.validateGstin(validGst), isNull); // 27 Maharashtra
      expect(AuthRepository.validateGstin('29AAACB1234C1ZB'), isNull); // 29 Karnataka
      expect(AuthRepository.validateGstin('07AAACR5055K1Z9'), isNull); // 07 Delhi
      expect(AuthRepository.validateGstin('33GSPTN0481G1ZA'), isNull); // 33 Tamil Nadu
      expect(AuthRepository.validateGstin('24AAACC1206D1ZM'), isNull); // 24 Gujarat

      // Lowercase and spaces normalized before validation
      expect(AuthRepository.validateGstin(validGst.toLowerCase()), isNull);
      expect(AuthRepository.validateGstin('29aaacb1234c1zb'), isNull);
      expect(AuthRepository.validateGstin(' 27 aapfu 0939f 1zv '), isNull);
      expect(AuthRepository.normalizeGstin(' 29 aaacb 1234c 1zb '), '29AAACB1234C1ZB');
    });
  });

  group('Module 1: Register Business Workspace (CreateBusinessScreen)', () {
    Future<({AuthNotifier notifier, _InMemoryBusinessAuthRepository repo})> pumpCreateScreen(
      WidgetTester tester, {
      BusinessModel? initialBusiness,
    }) async {
      SharedPreferences.setMockInitialValues({});
      final prefs = await SharedPreferences.getInstance();
      const user = UserModel(
        id: 1,
        username: 'owner',
        passwordHash: 'hash',
        fullName: 'Owner',
        role: 'owner',
      );
      final repo = _InMemoryBusinessAuthRepository(
        initialBusiness != null ? [initialBusiness] : [],
      );
      final notifier = AuthNotifier(repo, prefs);
      notifier.state = AuthState(
        status: AuthStatus.businessNotSelected,
        user: user,
        activeBusiness: initialBusiness,
      );

      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            sharedPreferencesProvider.overrideWithValue(prefs),
            authRepositoryProvider.overrideWithValue(repo),
            authProvider.overrideWith((ref) => notifier),
          ],
          child: MaterialApp(
            home: CreateBusinessScreen(initialBusiness: initialBusiness),
          ),
        ),
      );
      await tester.pumpAndSettle();
      return (notifier: notifier, repo: repo);
    }

    testWidgets('Rejects empty and invalid phone, email, and GSTIN and saves valid registration', (tester) async {
      tester.view.physicalSize = const Size(1280, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() {
        tester.view.resetPhysicalSize();
        tester.view.resetDevicePixelRatio();
      });

      final ctx = await pumpCreateScreen(tester);

      final nameField = find.widgetWithText(TextFormField, 'e.g. Company Name');
      final phoneField = find.widgetWithText(TextFormField, 'e.g. 9876543210');
      final emailField = find.widgetWithText(TextFormField, 'e.g. billing@company.com');
      final gstField = find.widgetWithText(TextFormField, 'e.g. 27AAPFU0939F1ZV');
      final submitBtn = find.widgetWithText(ElevatedButton, 'Complete Workspace Registration');

      // 1. Empty mandatory fields
      await tester.enterText(nameField, 'Apex Corp');
      await tester.ensureVisible(submitBtn);
      await tester.tap(submitBtn);
      await tester.pumpAndSettle();

      expect(find.text('Phone number is required.'), findsOneWidget);
      expect(find.text('Official email address is required.'), findsOneWidget);
      expect(find.text('GST number is required.'), findsOneWidget);
      expect(ctx.repo.createCalls, 0);

      // 2. Invalid phone with alphabets, invalid email (abc@), GSTIN < 15 chars
      await tester.enterText(phoneField, '98765abc10');
      await tester.enterText(emailField, 'abc@');
      await tester.enterText(gstField, '27AAPFU0939F1Z');
      await tester.ensureVisible(submitBtn);
      await tester.tap(submitBtn);
      await tester.pumpAndSettle();

      expect(
        find.text('Please enter a valid 10-digit Indian mobile number starting with 6, 7, 8, or 9.'),
        findsOneWidget,
      );
      expect(find.text('Please enter a valid email address.'), findsOneWidget);
      expect(find.text('GST number must be exactly 15 characters.'), findsOneWidget);
      expect(ctx.repo.createCalls, 0);

      // 3. Phone > 10 digits, email abc.com, GSTIN > 15 chars
      await tester.enterText(phoneField, '98765432101');
      await tester.enterText(emailField, 'abc.com');
      await tester.enterText(gstField, '27AAPFU0939F1ZV1');
      await tester.ensureVisible(submitBtn);
      await tester.tap(submitBtn);
      await tester.pumpAndSettle();

      expect(
        find.text('Please enter a valid 10-digit Indian mobile number starting with 6, 7, 8, or 9.'),
        findsOneWidget,
      );
      expect(find.text('Please enter a valid email address.'), findsOneWidget);
      expect(find.text('GST number must be exactly 15 characters.'), findsOneWidget);
      expect(ctx.repo.createCalls, 0);

      // 4. Phone < 10 digits, email abc@gmail, GSTIN invalid checksum
      await tester.enterText(phoneField, '987654321');
      await tester.enterText(emailField, 'abc@gmail');
      await tester.enterText(gstField, '27AAPFU0939F1Z0');
      await tester.ensureVisible(submitBtn);
      await tester.tap(submitBtn);
      await tester.pumpAndSettle();

      expect(
        find.text('Please enter a valid 10-digit Indian mobile number starting with 6, 7, 8, or 9.'),
        findsOneWidget,
      );
      expect(find.text('Please enter a valid email address.'), findsOneWidget);
      expect(find.text('GSTIN checksum is invalid. Please check the number.'), findsOneWidget);
      expect(ctx.repo.createCalls, 0);

      // 5. Valid inputs save successfully
      await tester.enterText(phoneField, validPhone);
      await tester.enterText(emailField, validEmail);
      await tester.enterText(gstField, validGst);
      await tester.ensureVisible(submitBtn);
      await tester.tap(submitBtn);
      await tester.pumpAndSettle();

      expect(ctx.repo.createCalls, 1);
      expect(ctx.repo.businessesById.values.first.phone, validPhone);
      expect(ctx.repo.businessesById.values.first.email, validEmail);
      expect(ctx.repo.businessesById.values.first.gstNumber, validGst);
    });

    testWidgets('Validates when editing an existing business workspace', (tester) async {
      tester.view.physicalSize = const Size(1280, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() {
        tester.view.resetPhysicalSize();
        tester.view.resetDevicePixelRatio();
      });

      const existing = BusinessModel(
        id: 5,
        ownerId: 1,
        name: 'Existing Biz',
        phone: validPhone,
        email: validEmail,
        gstNumber: validGst,
      );
      final ctx = await pumpCreateScreen(tester, initialBusiness: existing);

      final phoneField = find.widgetWithText(TextFormField, 'e.g. 9876543210');
      final submitBtn = find.widgetWithText(ElevatedButton, 'Save Business Profile Changes');

      await tester.enterText(phoneField, '5123456789');
      await tester.ensureVisible(submitBtn);
      await tester.tap(submitBtn);
      await tester.pumpAndSettle();

      expect(
        find.text('Please enter a valid 10-digit Indian mobile number starting with 6, 7, 8, or 9.'),
        findsOneWidget,
      );
      expect(ctx.repo.updateCalls, 0);

      // Valid edit saves
      await tester.enterText(phoneField, '7987654321');
      await tester.ensureVisible(submitBtn);
      await tester.tap(submitBtn);
      await tester.pumpAndSettle();

      expect(ctx.repo.updateCalls, 1);
      expect(ctx.repo.businessesById[5]?.phone, '7987654321');
    });
  });

  group('Module 2: Settings (Phone & GST Number Validation)', () {
    Future<({AuthNotifier notifier, _InMemoryBusinessAuthRepository repo})>
        pumpSettingsScreen(WidgetTester tester, BusinessModel business) async {
      SharedPreferences.setMockInitialValues({});
      final prefs = await SharedPreferences.getInstance();
      const user = UserModel(
        id: 1,
        username: 'owner',
        passwordHash: 'hash',
        fullName: 'Owner',
        role: 'owner',
      );
      final repo = _InMemoryBusinessAuthRepository([business]);
      final notifier = AuthNotifier(repo, prefs);
      notifier.state = AuthState(
        status: AuthStatus.authenticated,
        user: user,
        activeBusiness: business,
      );

      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            sharedPreferencesProvider.overrideWithValue(prefs),
            authRepositoryProvider.overrideWithValue(repo),
            authProvider.overrideWith((ref) => notifier),
            settingsRepositoryProvider.overrideWithValue(_FakeSettingsRepository()),
          ],
          child: const MaterialApp(home: SettingsScreen()),
        ),
      );
      await tester.pumpAndSettle();
      return (notifier: notifier, repo: repo);
    }

    testWidgets('Rejects invalid Phone and GSTIN in Settings and saves valid updates', (tester) async {
      tester.view.physicalSize = const Size(1280, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() {
        tester.view.resetPhysicalSize();
        tester.view.resetDevicePixelRatio();
      });

      const initialBiz = BusinessModel(
        id: 1,
        ownerId: 1,
        name: 'My Business',
        phone: validPhone,
        email: validEmail,
        gstNumber: validGst,
      );
      final ctx = await pumpSettingsScreen(tester, initialBiz);

      // ── Phone Validation in Settings ──
      await tester.tap(find.text('Phone'));
      await tester.pumpAndSettle();
      expect(find.text('Edit Phone'), findsOneWidget);

      // Empty phone rejected
      await tester.enterText(find.byType(TextFormField), '');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('Phone number is required.'), findsOneWidget);
      expect(find.text('Edit Phone'), findsOneWidget);
      expect(ctx.repo.updateCalls, 0);

      // Alphabets rejected
      await tester.enterText(find.byType(TextFormField), '98765abc10');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(
        find.text('Please enter a valid 10-digit Indian mobile number starting with 6, 7, 8, or 9.'),
        findsOneWidget,
      );
      expect(ctx.repo.updateCalls, 0);

      // Fewer than 10 digits rejected
      await tester.enterText(find.byType(TextFormField), '987654321');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('Edit Phone'), findsOneWidget);
      expect(ctx.repo.updateCalls, 0);

      // More than 10 digits rejected
      await tester.enterText(find.byType(TextFormField), '98765432101');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('Edit Phone'), findsOneWidget);
      expect(ctx.repo.updateCalls, 0);

      // Valid 10-digit Indian mobile number saves and closes dialog
      await tester.enterText(find.byType(TextFormField), '8123456789');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('Edit Phone'), findsNothing);
      expect(ctx.notifier.state.activeBusiness?.phone, '8123456789');
      expect(ctx.repo.updateCalls, 1);

      // ── GST Number Validation in Settings ──
      await tester.tap(find.text('GST Number'));
      await tester.pumpAndSettle();
      expect(find.text('Edit GST Number'), findsOneWidget);

      // Empty GST rejected
      await tester.enterText(find.byType(TextFormField), '');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('GST number is required.'), findsOneWidget);
      expect(find.text('Edit GST Number'), findsOneWidget);
      expect(ctx.repo.updateCalls, 1);

      // Fewer than 15 chars rejected
      await tester.enterText(find.byType(TextFormField), '27AAPFU0939F1Z');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('GST number must be exactly 15 characters.'), findsOneWidget);
      expect(ctx.repo.updateCalls, 1);

      // More than 15 chars rejected
      await tester.enterText(find.byType(TextFormField), '27AAPFU0939F1ZV1');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('GST number must be exactly 15 characters.'), findsOneWidget);
      expect(ctx.repo.updateCalls, 1);

      // Invalid checksum rejected (including 29AAACB1234C1Z5)
      await tester.enterText(find.byType(TextFormField), '29AAACB1234C1Z5');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('GSTIN checksum is invalid. Please check the number.'), findsOneWidget);
      expect(ctx.repo.updateCalls, 1);

      // Valid GSTIN saves and closes dialog (including lowercase + spaces converted to uppercase)
      await tester.enterText(find.byType(TextFormField), ' 29 aaacb 1234c 1zb ');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('Edit GST Number'), findsNothing);
      expect(ctx.notifier.state.activeBusiness?.gstNumber, '29AAACB1234C1ZB');
      expect(ctx.repo.updateCalls, 2);

      // Another valid GSTIN from a different state saves cleanly
      await tester.tap(find.text('GST Number'));
      await tester.pumpAndSettle();
      await tester.enterText(find.byType(TextFormField), '07AAACR5055K1Z9');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('Edit GST Number'), findsNothing);
      expect(ctx.notifier.state.activeBusiness?.gstNumber, '07AAACR5055K1Z9');
      expect(ctx.repo.updateCalls, 3);

      await tester.pump(const Duration(seconds: 5));
    });

    testWidgets('Updating Phone or GST in Settings succeeds even when legacy unrelated fields were invalid', (tester) async {
      tester.view.physicalSize = const Size(1280, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() {
        tester.view.resetPhysicalSize();
        tester.view.resetDevicePixelRatio();
      });

      const legacyBiz = BusinessModel(
        id: 2,
        ownerId: 1,
        name: 'Legacy Business',
        phone: '+91 98765 43210',
        email: 'legacy-invalid-email',
        gstNumber: 'INVALIDOLDGST',
      );
      final ctx = await pumpSettingsScreen(tester, legacyBiz);

      // Existing Settings data loads and displays correctly
      expect(find.text('Legacy Business'), findsOneWidget);
      expect(find.text('+91 98765 43210'), findsOneWidget);
      expect(find.text('INVALIDOLDGST'), findsOneWidget);

      // Fix Phone first despite legacy GST/Email
      await tester.tap(find.text('Phone'));
      await tester.pumpAndSettle();
      await tester.enterText(find.byType(TextFormField), '9876543210');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('Edit Phone'), findsNothing);
      expect(ctx.notifier.state.activeBusiness?.phone, '9876543210');
      expect(ctx.repo.updateCalls, 1);

      // Fix GSTIN next
      await tester.tap(find.text('GST Number'));
      await tester.pumpAndSettle();
      await tester.enterText(find.byType(TextFormField), '27aapfu0939f1zv');
      await tester.tap(find.text('Save'));
      await tester.pumpAndSettle();
      expect(find.text('Edit GST Number'), findsNothing);
      expect(ctx.notifier.state.activeBusiness?.gstNumber, '27AAPFU0939F1ZV');
      expect(ctx.repo.updateCalls, 2);

      await tester.pump(const Duration(seconds: 5));
    });
  });
}
