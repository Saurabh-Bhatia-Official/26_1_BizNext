// lib/features/suppliers/repositories/supplier_repository.dart

import 'dart:async';
import 'dart:io';

import 'package:http/http.dart' as http;

import '../../../core/constants/app_constants.dart';
import '../../../core/database/database_helper.dart';
import '../models/supplier_model.dart';
import '../services/supplier_http_service.dart';

class SupplierRepository {
  final DatabaseHelper _db;
  final bool _enableRemoteApi;
  final http.Client? _httpClient;

  SupplierRepository({
    DatabaseHelper? dbHelper,
    bool enableRemoteApi = true,
    http.Client? httpClient,
  })  : _db = dbHelper ?? DatabaseHelper.instance,
        _enableRemoteApi = enableRemoteApi,
        _httpClient = httpClient;

  static String normalizePhone(String? phone) {
    if (phone == null) return '';
    return phone.replaceAll(RegExp(r'[^0-9]'), '');
  }

  static bool _isConnectionError(Object error) {
    return error is SocketException ||
        error is TimeoutException ||
        error is http.ClientException;
  }

  Future<List<SupplierModel>> getSuppliers(int businessId, {bool includeInactive = false}) async {
    final localSuppliers = await _getLocalSuppliers(businessId, includeInactive: includeInactive);

    if (_enableRemoteApi) {
      try {
        final remoteSuppliers = await SupplierHttpService.getSuppliers(
          businessId: businessId,
          includeInactive: includeInactive,
          client: _httpClient,
        );
        final localById = {
          for (final s in localSuppliers)
            if (s.id != null) s.id!: s,
        };
        final mergedRemote = <SupplierModel>[];
        for (final remote in remoteSuppliers) {
          final existing = remote.id != null ? localById[remote.id!] : null;
          final merged = existing != null
              ? remote.copyWith(
                  companyName: existing.companyName,
                  state: existing.state,
                  pan: existing.pan,
                  contactPerson: existing.contactPerson,
                  paymentTerms: existing.paymentTerms,
                  creditLimit: existing.creditLimit,
                  openingBalance: existing.openingBalance,
                  bankDetails: existing.bankDetails,
                  notes: existing.notes,
                )
              : remote;
          await _db.upsertLocalRecord(
            AppConstants.tblSuppliers,
            merged.toMap(),
            notifyListeners: false,
          );
          mergedRemote.add(merged);
        }

        final remoteIds = mergedRemote.map((e) => e.id).whereType<int>().toSet();
        final combined = <SupplierModel>[
          ...mergedRemote,
          ...localSuppliers.where((s) => s.id == null || !remoteIds.contains(s.id)),
        ];
        combined.sort((a, b) => a.name.toLowerCase().compareTo(b.name.toLowerCase()));
        return combined;
      } catch (_) {
        // Fall back to local cache when backend is unreachable
      }
    }

    return localSuppliers;
  }

  Future<List<SupplierModel>> _getLocalSuppliers(int businessId, {bool includeInactive = false}) async {
    String where = 'business_id = ?';
    if (!includeInactive) {
      where += ' AND is_active = 1';
    }
    final db = await _db.database;
    final maps = await db.query(
      AppConstants.tblSuppliers,
      where: where,
      whereArgs: [businessId],
      orderBy: 'name ASC',
    );
    return maps.map((m) => SupplierModel.fromMap(m)).toList();
  }

  Future<SupplierModel?> getSupplierById(int id, int businessId) async {
    final db = await _db.database;
    final maps = await db.query(
      AppConstants.tblSuppliers,
      where: 'id = ? AND business_id = ?',
      whereArgs: [id, businessId],
    );
    return maps.isNotEmpty ? SupplierModel.fromMap(maps.first) : null;
  }

  Future<bool> isSupplierNameTaken(
    String name,
    int businessId, {
    int? excludeSupplierId,
  }) async {
    final target = name.trim().toLowerCase();
    if (target.isEmpty) return false;

    final local = await _getLocalSuppliers(businessId, includeInactive: true);
    for (final s in local) {
      if (excludeSupplierId != null && s.id == excludeSupplierId) continue;
      if (s.name.trim().toLowerCase() == target) {
        return true;
      }
    }
    return false;
  }

  Future<bool> isPhoneNumberTaken(
    String phone,
    int businessId, {
    int? excludeSupplierId,
  }) async {
    final normalizedTarget = normalizePhone(phone);
    if (normalizedTarget.isEmpty) return false;

    final suppliers = await getSuppliers(businessId, includeInactive: true);
    for (final s in suppliers) {
      if (excludeSupplierId != null && s.id == excludeSupplierId) continue;
      final rowPhone = normalizePhone(s.phone);
      if (rowPhone.isNotEmpty && rowPhone == normalizedTarget) {
        return true;
      }
    }
    return false;
  }

  Future<int> insertSupplier(SupplierModel supplier) async {
    final cleanName = supplier.name.trim();
    if (cleanName.isEmpty) {
      throw const SupplierHttpException('Supplier name is required.', 400);
    }
    if (supplier.balance < 0) {
      throw const SupplierHttpException('Supplier balance cannot be negative.', 400);
    }

    final sanitized = supplier.copyWith(
      name: cleanName,
      companyName: supplier.companyName?.trim(),
      contactPerson: supplier.contactPerson?.trim(),
      phone: supplier.phone?.trim(),
      email: supplier.email?.trim(),
      address: supplier.address?.trim(),
      state: supplier.state?.trim(),
      gstNumber: supplier.gstNumber?.trim().toUpperCase(),
      pan: supplier.pan?.trim().toUpperCase(),
      paymentTerms: supplier.paymentTerms?.trim(),
      bankDetails: supplier.bankDetails?.trim(),
      notes: supplier.notes?.trim(),
    );

    if (sanitized.phone != null &&
        sanitized.phone!.isNotEmpty &&
        await isPhoneNumberTaken(sanitized.phone!, sanitized.businessId)) {
      throw const SupplierHttpException('Mobile number already exists.', 409);
    }

    if (_enableRemoteApi) {
      try {
        final created = await SupplierHttpService.createSupplier(
          sanitized,
          client: _httpClient,
        );
        final id = await _db.upsertLocalRecord(AppConstants.tblSuppliers, created.toMap());
        return created.id ?? id;
      } on SupplierHttpException {
        rethrow;
      } catch (e) {
        if (!_isConnectionError(e)) rethrow;
      }
    }

    if (await isSupplierNameTaken(cleanName, sanitized.businessId)) {
      throw const SupplierHttpException('A supplier with this name already exists.', 409);
    }
    return await _db.insert(AppConstants.tblSuppliers, sanitized.toMap());
  }

  Future<int> updateSupplier(SupplierModel supplier) async {
    if (supplier.id == null) {
      throw const SupplierHttpException('Supplier ID is required for update.', 400);
    }
    final cleanName = supplier.name.trim();
    if (cleanName.isEmpty) {
      throw const SupplierHttpException('Supplier name is required.', 400);
    }
    if (supplier.balance < 0) {
      throw const SupplierHttpException('Supplier balance cannot be negative.', 400);
    }

    final sanitized = supplier.copyWith(
      name: cleanName,
      companyName: supplier.companyName?.trim(),
      contactPerson: supplier.contactPerson?.trim(),
      phone: supplier.phone?.trim(),
      email: supplier.email?.trim(),
      address: supplier.address?.trim(),
      state: supplier.state?.trim(),
      gstNumber: supplier.gstNumber?.trim().toUpperCase(),
      pan: supplier.pan?.trim().toUpperCase(),
      paymentTerms: supplier.paymentTerms?.trim(),
      bankDetails: supplier.bankDetails?.trim(),
      notes: supplier.notes?.trim(),
    );

    if (sanitized.phone != null &&
        sanitized.phone!.isNotEmpty &&
        await isPhoneNumberTaken(
          sanitized.phone!,
          sanitized.businessId,
          excludeSupplierId: sanitized.id,
        )) {
      throw const SupplierHttpException('Mobile number already exists.', 409);
    }

    if (_enableRemoteApi) {
      try {
        final updated = await SupplierHttpService.updateSupplier(
          sanitized,
          client: _httpClient,
        );
        await _db.upsertLocalRecord(AppConstants.tblSuppliers, updated.toMap());
        return updated.id ?? supplier.id!;
      } on SupplierHttpException {
        rethrow;
      } catch (e) {
        if (!_isConnectionError(e)) rethrow;
      }
    }

    if (await isSupplierNameTaken(cleanName, sanitized.businessId, excludeSupplierId: sanitized.id)) {
      throw const SupplierHttpException('A supplier with this name already exists.', 409);
    }
    return await _db.update(AppConstants.tblSuppliers, sanitized.toMap(), supplier.id!);
  }

  Future<int> deleteSupplier(int id, {int? businessId}) async {
    final effectiveBizId = businessId ?? await _db.getActiveBusinessId();
    if (_enableRemoteApi && effectiveBizId != null) {
      try {
        await SupplierHttpService.deleteSupplier(
          supplierId: id,
          businessId: effectiveBizId,
          client: _httpClient,
        );
        final db = await _db.database;
        final count = await db.update(
          AppConstants.tblSuppliers,
          {'is_active': 0},
          where: 'id = ? AND business_id = ?',
          whereArgs: [id, effectiveBizId],
        );
        if (count > 0) _db.notify(AppConstants.tblSuppliers);
        return count;
      } on SupplierHttpException {
        rethrow;
      } catch (e) {
        if (!_isConnectionError(e)) rethrow;
      }
    }
    // Soft delete
    return await _db.update(AppConstants.tblSuppliers, {'is_active': 0}, id);
  }

  Future<List<Map<String, dynamic>>> getSupplierPurchases(int supplierId, int businessId) async {
    return await _db.rawQuery('''
      SELECT p.*, COUNT(pi.id) as total_items
      FROM ${AppConstants.tblPurchases} p
      LEFT JOIN ${AppConstants.tblPurchaseItems} pi ON p.id = pi.purchase_id
      WHERE p.supplier_id = ? AND p.business_id = ?
      GROUP BY p.id
      ORDER BY p.date DESC
    ''', [supplierId, businessId]);
  }
}
