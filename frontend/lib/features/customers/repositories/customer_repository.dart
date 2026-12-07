// lib/features/customers/repositories/customer_repository.dart

import 'dart:async';
import 'dart:io';

import 'package:http/http.dart' as http;

import '../../../core/constants/app_constants.dart';
import '../../../core/database/database_helper.dart';
import '../models/customer_model.dart';
import '../services/customer_http_service.dart';

class CustomerRepository {
  final DatabaseHelper _db;
  final bool _enableRemoteApi;
  final http.Client? _httpClient;

  CustomerRepository({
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

  Future<List<CustomerModel>> getCustomers(int businessId) async {
    if (_enableRemoteApi) {
      try {
        final remoteCustomers = await CustomerHttpService.getCustomers(
          businessId: businessId,
          client: _httpClient,
        );
        for (final c in remoteCustomers) {
          await _db.upsertLocalRecord(
            AppConstants.tblCustomers,
            c.toMap(),
            notifyListeners: false,
          );
        }
        final localRows = await _getLocalCustomers(businessId);
        final remoteIds = remoteCustomers.map((e) => e.id).whereType<int>().toSet();
        final merged = <CustomerModel>[
          ...remoteCustomers,
          ...localRows.where((c) => c.id == null || !remoteIds.contains(c.id)),
        ];
        merged.sort((a, b) => a.name.toLowerCase().compareTo(b.name.toLowerCase()));
        return merged;
      } catch (e) {
        if (!_isConnectionError(e)) {
          // Fall back to local cache only when offline/unreachable; still read local on format/transient error
        }
      }
    }
    return _getLocalCustomers(businessId);
  }

  Future<List<CustomerModel>> _getLocalCustomers(int businessId) async {
    final maps = await _db.rawQuery(
      '''
      SELECT c.*, ct.name as customer_type_name
      FROM ${AppConstants.tblCustomers} c
      LEFT JOIN ${AppConstants.tblCustomerTypes} ct ON c.customer_type_id = ct.id
      WHERE c.business_id = ?
      ORDER BY c.name ASC
    ''',
      [businessId],
    );
    return maps.map((m) => CustomerModel.fromMap(m)).toList();
  }

  Future<int> insertCustomer(CustomerModel customer) async {
    final cleanPhone = normalizePhone(customer.phone);
    final sanitized = customer.copyWith(
      phone: cleanPhone.isEmpty ? (customer.phone?.trim()) : cleanPhone,
      name: customer.name.trim(),
      email: customer.email?.trim(),
      address: customer.address?.trim(),
      gstNumber: customer.gstNumber?.trim(),
    );

    if (_enableRemoteApi) {
      try {
        final created = await CustomerHttpService.createCustomer(
          sanitized,
          client: _httpClient,
        );
        final id = await _db.upsertLocalRecord(AppConstants.tblCustomers, created.toMap());
        return created.id ?? id;
      } on CustomerHttpException {
        rethrow;
      } catch (e) {
        if (!_isConnectionError(e)) rethrow;
      }
    }

    return await _db.insert(AppConstants.tblCustomers, sanitized.toMap());
  }

  Future<bool> isPhoneNumberTaken(
    String phone,
    int businessId, {
    int? excludeCustomerId,
  }) async {
    final normalizedTarget = normalizePhone(phone);
    if (normalizedTarget.isEmpty) return false;

    final db = await _db.database;
    final rows = await db.query(
      AppConstants.tblCustomers,
      columns: ['id', 'phone'],
      where: 'business_id = ?',
      whereArgs: [businessId],
    );

    for (final row in rows) {
      final rowId = (row['id'] as num?)?.toInt();
      if (excludeCustomerId != null && rowId == excludeCustomerId) {
        continue;
      }
      final rowPhone = normalizePhone(row['phone']?.toString());
      if (rowPhone.isNotEmpty && rowPhone == normalizedTarget) {
        return true;
      }
    }

    return false;
  }

  Future<int> updateCustomer(CustomerModel customer) async {
    if (customer.id == null) {
      throw const CustomerHttpException('A valid customer ID is required to update the record.', 400);
    }

    final cleanPhone = normalizePhone(customer.phone);
    final sanitized = customer.copyWith(
      phone: cleanPhone.isEmpty ? (customer.phone?.trim()) : cleanPhone,
      name: customer.name.trim(),
      email: customer.email?.trim(),
      address: customer.address?.trim(),
      gstNumber: customer.gstNumber?.trim(),
    );

    if (_enableRemoteApi) {
      try {
        final updated = await CustomerHttpService.updateCustomer(
          sanitized,
          client: _httpClient,
        );
        await _db.upsertLocalRecord(AppConstants.tblCustomers, updated.toMap());
        return updated.id ?? customer.id!;
      } on CustomerHttpException {
        rethrow;
      } catch (e) {
        if (!_isConnectionError(e)) rethrow;
      }
    }

    return await _db.update(
      AppConstants.tblCustomers,
      sanitized.toMap(),
      customer.id!,
    );
  }

  Future<int> deleteCustomer(int id, {int? businessId}) async {
    final effectiveBizId = businessId ?? await _db.getActiveBusinessId();
    if (_enableRemoteApi && effectiveBizId != null) {
      try {
        await CustomerHttpService.deleteCustomer(
          customerId: id,
          businessId: effectiveBizId,
          client: _httpClient,
        );
        final db = await _db.database;
        final deleted = await db.delete(
          AppConstants.tblCustomers,
          where: 'id = ? AND business_id = ?',
          whereArgs: [id, effectiveBizId],
        );
        if (deleted > 0) {
          _db.notify(AppConstants.tblCustomers);
        }
        return deleted;
      } on CustomerHttpException {
        rethrow;
      } catch (e) {
        if (!_isConnectionError(e)) rethrow;
      }
    }

    if (businessId != null) {
      final db = await _db.database;
      final count = await db.delete(
        AppConstants.tblCustomers,
        where: 'id = ? AND business_id = ?',
        whereArgs: [id, businessId],
      );
      if (count > 0) _db.notify(AppConstants.tblCustomers);
      return count;
    }
    return await _db.delete(AppConstants.tblCustomers, id);
  }

  Future<CustomerModel?> getCustomerById(int id, {int? businessId}) async {
    final whereClause = businessId != null
        ? 'WHERE c.id = ? AND c.business_id = ?'
        : 'WHERE c.id = ?';
    final args = businessId != null ? [id, businessId] : [id];
    final maps = await _db.rawQuery(
      '''
      SELECT c.*, ct.name as customer_type_name
      FROM ${AppConstants.tblCustomers} c
      LEFT JOIN ${AppConstants.tblCustomerTypes} ct ON c.customer_type_id = ct.id
      $whereClause
    ''',
      args,
    );
    return maps.isNotEmpty ? CustomerModel.fromMap(maps.first) : null;
  }

  Future<List<CustomerModel>> searchCustomers(String query, int businessId) async {
    final cleanQuery = query.trim();
    if (cleanQuery.isEmpty) return getCustomers(businessId);
    final pattern = '%$cleanQuery%';
    final maps = await _db.rawQuery(
      '''
      SELECT c.*, ct.name as customer_type_name
      FROM ${AppConstants.tblCustomers} c
      LEFT JOIN ${AppConstants.tblCustomerTypes} ct ON c.customer_type_id = ct.id
      WHERE c.business_id = ?
        AND (c.name LIKE ? OR c.phone LIKE ? OR c.email LIKE ?)
      ORDER BY c.name ASC
    ''',
      [businessId, pattern, pattern, pattern],
    );
    return maps.map((m) => CustomerModel.fromMap(m)).toList();
  }

  Future<List<CustomerModel>> filterCustomers(
    int businessId, {
    String? name,
    String? phone,
    String? email,
    int? customerTypeId,
  }) async {
    final whereConditions = <String>['c.business_id = ?'];
    final whereArgs = <dynamic>[businessId];

    if (name != null && name.trim().isNotEmpty) {
      whereConditions.add('c.name LIKE ?');
      whereArgs.add('%${name.trim()}%');
    }
    if (phone != null && phone.trim().isNotEmpty) {
      whereConditions.add('c.phone LIKE ?');
      whereArgs.add('%${phone.trim()}%');
    }
    if (email != null && email.trim().isNotEmpty) {
      whereConditions.add('c.email LIKE ?');
      whereArgs.add('%${email.trim()}%');
    }
    if (customerTypeId != null) {
      whereConditions.add('c.customer_type_id = ?');
      whereArgs.add(customerTypeId);
    }

    final maps = await _db.rawQuery(
      '''
      SELECT c.*, ct.name as customer_type_name
      FROM ${AppConstants.tblCustomers} c
      LEFT JOIN ${AppConstants.tblCustomerTypes} ct ON c.customer_type_id = ct.id
      WHERE ${whereConditions.join(' AND ')}
      ORDER BY c.name ASC
    ''',
      whereArgs,
    );
    return maps.map((m) => CustomerModel.fromMap(m)).toList();
  }
}
