// lib/features/auth/repositories/auth_repository.dart

import '../../../core/constants/app_constants.dart';
import '../../../core/database/database_helper.dart';
import '../models/business_model.dart';
import '../models/user_model.dart';

class AuthRepository {
  final DatabaseHelper _db = DatabaseHelper.instance;
  static const String _gstinCharset = '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ';
  static final RegExp _emailRegex = RegExp(
    r'^[^@\s]+@(?:[A-Za-z0-9-]+\.)+[A-Za-z]{2,}$',
  );
  static final RegExp _indianPhoneRegex = RegExp(r'^[6-9][0-9]{9}$');
  static final RegExp _gstinRegex = RegExp(
    r'^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$',
  );

  static String? validateEmail(String? value, {String? emptyMessage}) {
    final email = value?.trim() ?? '';
    if (email.isEmpty) {
      return emptyMessage ?? 'Please enter a valid email address.';
    }
    if (!_emailRegex.hasMatch(email)) {
      return 'Please enter a valid email address.';
    }
    return null;
  }

  static String? validateIndianPhone(String? value) {
    final raw = value ?? '';
    if (raw.trim().isEmpty) {
      return 'Phone number is required.';
    }
    if (!_indianPhoneRegex.hasMatch(raw)) {
      return 'Please enter a valid 10-digit Indian mobile number starting with 6, 7, 8, or 9.';
    }
    return null;
  }

  static String? validateGstin(String? value) {
    final raw = value ?? '';
    if (raw.trim().isEmpty) {
      return 'GST number is required.';
    }
    final gst = normalizeGstin(raw);
    if (gst.length != 15) {
      return 'GST number must be exactly 15 characters.';
    }
    if (!_gstinRegex.hasMatch(gst)) {
      return 'Please enter a valid 15-character GSTIN (e.g. 27AAPFU0939F1ZV).';
    }
    final stateCode = int.tryParse(gst.substring(0, 2));
    if (stateCode == null ||
        !((stateCode >= 1 && stateCode <= 38) ||
            stateCode == 97 ||
            stateCode == 99)) {
      return 'GSTIN contains an invalid Indian state code.';
    }
    if (!_isValidGstinChecksum(gst)) {
      return 'GSTIN checksum is invalid. Please check the number.';
    }
    return null;
  }

  static String normalizeGstin(String? value) {
    return (value ?? '').replaceAll(RegExp(r'\s+'), '').toUpperCase();
  }

  static bool _isValidGstinChecksum(String gstin) {
    int sum = 0;
    for (int i = 0; i < 14; i++) {
      final codePoint = _gstinCharset.indexOf(gstin[i]);
      if (codePoint < 0) return false;
      final factor = (i % 2 == 0) ? 1 : 2;
      final product = codePoint * factor;
      final digit = (product ~/ 36) + (product % 36);
      sum += digit;
    }
    final checkCodePoint = (36 - (sum % 36)) % 36;
    return gstin[14] == _gstinCharset[checkCodePoint];
  }

  // ── Authentication ─────────────────────────────────────────────────────────

  /// Returns user if credentials match, null otherwise.
  Future<UserModel?> login(String username, String password) async {
    final rows = await _db.queryAll(
      AppConstants.tblUsers,
      where: 'username = ? AND is_active = 1',
      whereArgs: [username.trim().toLowerCase()],
    );

    if (rows.isEmpty) return null;

    final user = UserModel.fromMap(rows.first);
    if (!DatabaseHelper.verifyPassword(password, user.passwordHash)) return null;

    return user;
  }

  Future<UserModel?> getUserById(int id) async {
    final row = await _db.queryById(AppConstants.tblUsers, id);
    return row != null ? UserModel.fromMap(row) : null;
  }

  // ── Business ───────────────────────────────────────────────────────────────

  /// All businesses accessible by a user, with their role in each.
  Future<List<BusinessModel>> getBusinessesForUser(int userId) async {
    final rows = await _db.rawQuery('''
      SELECT b.*, ub.role AS user_role
      FROM ${AppConstants.tblBusinesses} b
      INNER JOIN ${AppConstants.tblUserBusinesses} ub
        ON b.id = ub.business_id
      WHERE ub.user_id = ? AND b.is_active = 1
      ORDER BY b.name ASC
    ''', [userId]);

    return rows.map(BusinessModel.fromMap).toList();
  }

  Future<BusinessModel?> getBusinessById(int id) async {
    final row = await _db.queryById(AppConstants.tblBusinesses, id);
    return row != null ? BusinessModel.fromMap(row) : null;
  }

  /// Creates a new business and links it to the user.
  Future<BusinessModel> createBusiness({
    required BusinessModel business,
    required int userId,
    String role = AppConstants.roleOwner,
  }) async {
    final sanitized = _validateAndSanitizeBusiness(
      business,
      validatePhone: true,
      validateEmail: true,
      validateGst: true,
    );
    final data = sanitized.toMap();
    data['owner_id'] = userId;

    final bizId = await _db.insert(AppConstants.tblBusinesses, data);

    // Link user ↔ business
    await _db.insert(AppConstants.tblUserBusinesses, {
      'user_id': userId,
      'business_id': bizId,
      'role': role,
    });

    // Seed all default data for new business (Categories, Accounts, Settings)
    await _db.seedBusinessDefaults(bizId);

    return sanitized.copyWith(id: bizId, ownerId: userId);
  }

  Future<BusinessModel> updateBusiness(
    BusinessModel business, {
    bool validatePhone = true,
    bool validateEmail = true,
    bool validateGst = true,
  }) async {
    final sanitized = _validateAndSanitizeBusiness(
      business,
      validatePhone: validatePhone,
      validateEmail: validateEmail,
      validateGst: validateGst,
    );
    await _db.update(AppConstants.tblBusinesses, sanitized.toMap(), sanitized.id!);
    return sanitized;
  }

  BusinessModel _validateAndSanitizeBusiness(
    BusinessModel business, {
    required bool validatePhone,
    required bool validateEmail,
    required bool validateGst,
  }) {
    final rawPhone = business.phone ?? '';
    if (validatePhone) {
      final phoneError = validateIndianPhone(rawPhone);
      if (phoneError != null) {
        throw FormatException(phoneError);
      }
    }

    final rawEmail = business.email ?? '';
    if (validateEmail) {
      final emailError = AuthRepository.validateEmail(
        rawEmail,
        emptyMessage: 'Official email address is required.',
      );
      if (emailError != null) {
        throw FormatException(emailError);
      }
    }

    final rawGst = business.gstNumber ?? '';
    if (validateGst) {
      final gstError = validateGstin(rawGst);
      if (gstError != null) {
        throw FormatException(gstError);
      }
    }

    return business.copyWith(
      phone: rawPhone.trim().isEmpty ? business.phone : rawPhone.trim(),
      email: rawEmail.trim().isEmpty ? business.email : rawEmail.trim(),
      gstNumber: rawGst.trim().isEmpty ? business.gstNumber : normalizeGstin(rawGst),
    );
  }

  Future<void> deleteBusiness(int id) async {
    // Soft delete: set is_active = 0
    await _db.update(AppConstants.tblBusinesses, {'is_active': 0}, id);
  }

  // ── User Management ────────────────────────────────────────────────────────

  Future<UserModel> createUser({
    required String username,
    required String password,
    required String fullName,
    String? email,
    String? phone,
    String role = AppConstants.roleAdmin,
    required int businessId,
  }) async {
    final user = UserModel(
      username: username.trim().toLowerCase(),
      passwordHash: DatabaseHelper.hashPassword(password),
      fullName: fullName.trim(),
      email: email?.trim(),
      phone: phone?.trim(),
      role: role,
    );

    final userId = await _db.insert(AppConstants.tblUsers, user.toMap());

    await _db.insert(AppConstants.tblUserBusinesses, {
      'user_id': userId,
      'business_id': businessId,
      'role': role,
    });

    return user.copyWith(id: userId);
  }

  Future<bool> isUsernameTaken(String username) async {
    final rows = await _db.queryAll(
      AppConstants.tblUsers,
      where: 'username = ?',
      whereArgs: [username.trim().toLowerCase()],
    );
    return rows.isNotEmpty;
  }

  Future<UserModel> registerUser({
    required String username,
    required String password,
    required String fullName,
    String? email,
    String? phone,
  }) async {
    final user = UserModel(
      username: username.trim().toLowerCase(),
      passwordHash: DatabaseHelper.hashPassword(password),
      fullName: fullName.trim(),
      email: email?.trim(),
      phone: phone?.trim(),
      role: AppConstants.roleOwner,
    );

    final userId = await _db.insert(AppConstants.tblUsers, user.toMap());
    return user.copyWith(id: userId);
  }

  Future<List<UserModel>> getAllUsers() async {
    final rows = await _db.queryAll(AppConstants.tblUsers, where: 'is_active = 1', orderBy: 'full_name ASC');
    return rows.map(UserModel.fromMap).toList();
  }

  Future<List<UserModel>> getUsersForBusiness(int businessId) async {
    final rows = await _db.rawQuery('''
      SELECT u.*
      FROM ${AppConstants.tblUsers} u
      INNER JOIN ${AppConstants.tblUserBusinesses} ub ON u.id = ub.user_id
      WHERE ub.business_id = ? AND u.is_active = 1
      ORDER BY u.full_name ASC
    ''', [businessId]);
    return rows.map(UserModel.fromMap).toList();
  }

  Future<void> changePassword(int userId, String newPassword) async {
    await _db.update(
      AppConstants.tblUsers,
      {'password_hash': DatabaseHelper.hashPassword(newPassword)},
      userId,
    );
  }

  Future<UserModel> updateUser(UserModel user, {bool validateEmail = false}) async {
    final trimmedEmail = user.email?.trim();
    if (validateEmail || (trimmedEmail != null && trimmedEmail.isNotEmpty)) {
      final emailError = AuthRepository.validateEmail(trimmedEmail);
      if (emailError != null) {
        throw FormatException(emailError);
      }
    }
    final sanitized = trimmedEmail != null ? user.copyWith(email: trimmedEmail) : user;
    await _db.update(AppConstants.tblUsers, sanitized.toMap(), sanitized.id!);
    return sanitized;
  }
}
