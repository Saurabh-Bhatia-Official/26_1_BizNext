// lib/features/customers/repositories/customer_repository.dart

import '../../../core/constants/app_constants.dart';
import '../../../core/database/database_helper.dart';
import '../models/customer_model.dart';

class CustomerRepository {
  final DatabaseHelper _db = DatabaseHelper.instance;

  Future<List<CustomerModel>> getCustomers(int businessId) async {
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
    return await _db.insert(AppConstants.tblCustomers, customer.toMap());
  }

  Future<bool> isPhoneNumberTaken(
    String phone,
    int businessId, {
    int? excludeCustomerId,
  }) async {
    if (phone.trim().isEmpty) return false;

    final maps = await _db.rawQuery(
      '''
    SELECT id
    FROM ${AppConstants.tblCustomers}
    WHERE business_id = ?
      AND phone = ?
      AND (? IS NULL OR id != ?)
    LIMIT 1
  ''',
      [businessId, phone.trim(), excludeCustomerId, excludeCustomerId],
    );

    return maps.isNotEmpty;
  }

  Future<int> updateCustomer(CustomerModel customer) async {
    return await _db.update(
      AppConstants.tblCustomers,
      customer.toMap(),
      customer.id!,
    );
  }

  Future<int> deleteCustomer(int id, {int? businessId}) async {
    if (businessId != null) {
      final db = await _db.database;
      return await db.delete(
        AppConstants.tblCustomers,
        where: 'id = ? AND business_id = ?',
        whereArgs: [id, businessId],
      );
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
