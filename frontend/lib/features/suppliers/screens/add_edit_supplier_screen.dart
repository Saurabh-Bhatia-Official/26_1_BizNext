// lib/features/suppliers/screens/add_edit_supplier_screen.dart
import 'package:flutter/services.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/providers/notification_provider.dart';
import '../../../core/theme/app_theme.dart';
import '../../auth/providers/auth_provider.dart';
import '../models/supplier_model.dart';
import '../providers/supplier_provider.dart';
import '../../../core/services/shortcut_service.dart';

class AddEditSupplierScreen extends ConsumerStatefulWidget {
  final SupplierModel? supplier;
  const AddEditSupplierScreen({super.key, this.supplier});

  @override
  ConsumerState<AddEditSupplierScreen> createState() => _AddEditSupplierScreenState();
}

class _AddEditSupplierScreenState extends ConsumerState<AddEditSupplierScreen> {
  final _formKey = GlobalKey<FormState>();
  late final TextEditingController _nameCtrl;
  late final TextEditingController _companyCtrl;
  late final TextEditingController _contactPersonCtrl;
  late final TextEditingController _phoneCtrl;
  late final TextEditingController _emailCtrl;
  late final TextEditingController _addressCtrl;
  late final TextEditingController _stateCtrl;
  late final TextEditingController _gstCtrl;
  late final TextEditingController _panCtrl;
  late final TextEditingController _paymentTermsCtrl;
  late final TextEditingController _creditLimitCtrl;
  late final TextEditingController _openingBalanceCtrl;
  late final TextEditingController _bankDetailsCtrl;
  late final TextEditingController _notesCtrl;
  bool _isSaving = false;
  String? _phoneDuplicateError;

  bool get isEditing => widget.supplier != null;

  @override
  void initState() {
    super.initState();
    final s = widget.supplier;
    _nameCtrl = TextEditingController(text: s?.name ?? '');
    _companyCtrl = TextEditingController(text: s?.companyName ?? '');
    _contactPersonCtrl = TextEditingController(text: s?.contactPerson ?? '');
    _phoneCtrl = TextEditingController(text: s?.phone ?? '');
    _emailCtrl = TextEditingController(text: s?.email ?? '');
    _addressCtrl = TextEditingController(text: s?.address ?? '');
    _stateCtrl = TextEditingController(text: s?.state ?? '');
    _gstCtrl = TextEditingController(text: s?.gstNumber ?? '');
    _panCtrl = TextEditingController(text: s?.pan ?? '');
    _paymentTermsCtrl = TextEditingController(text: s?.paymentTerms ?? 'Net 30');
    _creditLimitCtrl = TextEditingController(text: s != null && s.creditLimit > 0 ? s.creditLimit.toString() : '');
    _openingBalanceCtrl = TextEditingController(text: s != null ? s.openingBalance.toString() : '0');
    _bankDetailsCtrl = TextEditingController(text: s?.bankDetails ?? '');
    _notesCtrl = TextEditingController(text: s?.notes ?? '');
    _phoneCtrl.addListener(_clearPhoneDuplicateError);
  }

  void _clearPhoneDuplicateError() {
    if (_phoneDuplicateError != null && mounted) {
      setState(() => _phoneDuplicateError = null);
    }
  }

  @override
  void dispose() {
    _phoneCtrl.removeListener(_clearPhoneDuplicateError);
    for (final c in [
      _nameCtrl, _companyCtrl, _contactPersonCtrl, _phoneCtrl, _emailCtrl,
      _addressCtrl, _stateCtrl, _gstCtrl, _panCtrl, _paymentTermsCtrl,
      _creditLimitCtrl, _openingBalanceCtrl, _bankDetailsCtrl, _notesCtrl
    ]) {
      c.dispose();
    }
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final formState = ref.watch(supplierFormProvider);
    final shortcuts = ref.watch(shortcutSettingsProvider);
    final saveShortcut = shortcuts['save'] ?? ShortcutNotifier.defaults['save']?.defaultShortcut ?? '';
    final saveBtnLabel = isEditing ? 'Save Changes' : 'Register Supplier';
    final saveBtnText = saveShortcut.isNotEmpty ? '$saveBtnLabel ($saveShortcut)' : saveBtnLabel;

    return AppShortcut(
      actionId: 'cancel',
      onPressed: () => Navigator.maybePop(context),
      child: Scaffold(
        backgroundColor: isDark ? AppColors.darkBg : AppColors.lightBg,
        appBar: AppBar(
          title: Text(isEditing ? 'Edit Supplier' : 'Register New Supplier'),
          backgroundColor: Colors.transparent,
          centerTitle: true,
        ),
        body: LayoutBuilder(
          builder: (context, constraints) {
            final isPhone = constraints.maxWidth < 650;

            return Center(
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 860),
                child: SingleChildScrollView(
                  padding: EdgeInsets.symmetric(horizontal: isPhone ? 14 : 24, vertical: isPhone ? 16 : 24),
                  child: Form(
                    key: _formKey,
                    child: Column(
                      children: [
                        _FormCard(
                          title: 'Supplier & Business Profile',
                          isDark: isDark,
                          isPhone: isPhone,
                          children: [
                            _SupplierField(
                              controller: _nameCtrl,
                              label: 'Supplier Display Name *',
                              hint: 'e.g. ABC Wholesalers Ltd',
                              icon: Icons.business_rounded,
                             validator: (value) {
  final name = value?.trim() ?? '';

  if (name.isEmpty) {
    return 'Supplier name is required';
  }

  if (name.length < 2 || name.length > 100) {
    return 'Name must be between 2 and 100 characters';
  }

  if (!RegExp(r'[a-zA-Z]').hasMatch(name)) {
    return 'Name must contain at least one letter';
  }

  return null;
},
                            ),
                            const SizedBox(height: 18),
                            _ResponsiveSupplierRow(
                              isPhone: isPhone,
                              children: [
                                _SupplierField(
  controller: _companyCtrl,
  label: 'Company Legal Name',
  hint: 'Official registered entity name',
  icon: Icons.domain_rounded,
  validator: (value) {
    final name = value?.trim() ?? '';

    if (name.isEmpty) return null;

    if (!RegExp(r'[a-zA-Z]').hasMatch(name)) {
      return 'Company name must contain at least one letter';
    }

    return null;
  },
),
                               _SupplierField(
  controller: _contactPersonCtrl,
  label: 'Contact Person / Rep',
  hint: 'Key account manager name',
  icon: Icons.person_rounded,
),
                              ],
                            ),
                            const SizedBox(height: 18),
                            _ResponsiveSupplierRow(
                              isPhone: isPhone,
                              children: [
                               _SupplierField(
  controller: _phoneCtrl,
  label: 'Phone / Mobile',
  hint: '10-digit mobile number',
  icon: Icons.phone_rounded,
  keyboardType: TextInputType.number,
  inputFormatters: [
  FilteringTextInputFormatter.digitsOnly,
  LengthLimitingTextInputFormatter(10),
],
  validator: (value) {
    final phone = value?.trim() ?? '';

    if (phone.isEmpty) return null;

    if (!RegExp(r'^[6-9][0-9]{9}$').hasMatch(phone)) {
      return 'Enter a valid 10-digit mobile number';
    }

    if (_phoneDuplicateError != null) {
      return _phoneDuplicateError;
    }

    return null;
  },
),
                               _SupplierField(
  controller: _emailCtrl,
  label: 'Email Address',
  hint: 'orders@supplier.com',
  icon: Icons.email_rounded,
  keyboardType: TextInputType.emailAddress,
  validator: (value) {
    final email = value?.trim() ?? '';
    if (email.isEmpty) return null;
    if (!RegExp(r'^[^@\s]+@[^@\s]+\.[^@\s]+$').hasMatch(email)) {
      return 'Enter a valid email address';
    }
    return null;
  },
),
                              ],
                            ),
                          ],
                        ),
                        SizedBox(height: isPhone ? 16 : 24),

                        _FormCard(
                          title: 'Tax Compliance & Credit Terms',
                          isDark: isDark,
                          isPhone: isPhone,
                          children: [
                            _ResponsiveSupplierRow(
                              isPhone: isPhone,
                              children: [
                                _SupplierField(
  controller: _gstCtrl,
  label: 'GSTIN / Tax ID',
  hint: '15-digit GST Number',
  icon: Icons.tag_rounded,
  maxLength: 15,
  textCapitalization: TextCapitalization.characters,
  inputFormatters: [
    FilteringTextInputFormatter.allow(RegExp(r'[a-zA-Z0-9]')),
    _SupplierUpperCaseTextFormatter(),
    LengthLimitingTextInputFormatter(15),
  ],
  validator: (value) {
    final gst = value?.trim().toUpperCase() ?? '';
    if (gst.isEmpty) return null;
    final gstRegex = RegExp(r'^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$');
    if (!gstRegex.hasMatch(gst)) {
      return 'Enter a valid 15-character GSTIN';
    }
    return null;
  },
),
                               _SupplierField(
  controller: _panCtrl,
  label: 'PAN Card Number',
  hint: 'Permanent Account Number',
  icon: Icons.badge_rounded,
  maxLength: 10,
  textCapitalization: TextCapitalization.characters,
  inputFormatters: [
    FilteringTextInputFormatter.allow(RegExp(r'[a-zA-Z0-9]')),
    _SupplierUpperCaseTextFormatter(),
    LengthLimitingTextInputFormatter(10),
  ],
  validator: (value) {
    final pan = value?.trim().toUpperCase() ?? '';
    if (pan.isEmpty) return null;
    if (!RegExp(r'^[A-Z]{5}[0-9]{4}[A-Z]$').hasMatch(pan)) {
      return 'Enter a valid 10-character PAN (e.g. AABCU9603R)';
    }
    return null;
  },
),
                              ],
                            ),
                            const SizedBox(height: 18),
                            _ResponsiveSupplierRow(
                              isPhone: isPhone,
                              children: [
                               _SupplierField(
  controller: _paymentTermsCtrl,
  label: 'Payment Terms',
  hint: 'e.g. Net 30, Due on Receipt',
  icon: Icons.schedule_rounded,
),
                               _SupplierField(
  controller: _creditLimitCtrl,
  label: 'Credit Limit ₹',
  hint: '0.00',
  icon: Icons.credit_card_rounded,
  keyboardType: const TextInputType.numberWithOptions(decimal: true),
  validator: (value) {
    final amount = value?.trim() ?? '';

    if (amount.isEmpty) return null;

    final amountRegex = RegExp(r'^\d+(\.\d{1,2})?$');

    if (!amountRegex.hasMatch(amount)) {
      return 'Enter a valid amount (maximum 2 decimal places)';
    }

    if ((double.tryParse(amount) ?? -1) < 0) {
      return 'Amount cannot be negative';
    }

    return null;
  },
),
                              ],
                            ),
                            const SizedBox(height: 18),
                           _SupplierField(
  controller: _openingBalanceCtrl,
  label: 'Opening Balance (Payable) ₹',
  hint: '0.00',
  icon: Icons.account_balance_wallet_rounded,
  keyboardType: const TextInputType.numberWithOptions(decimal: true),
  helperText: 'Initial outstanding owed to this supplier upon setup',
  validator: (value) {
    final amount = value?.trim() ?? '';
    if (amount.isEmpty) return null;
    final parsed = double.tryParse(amount);
    if (parsed == null) {
      return 'Enter a valid numeric amount';
    }
    if (parsed < 0) {
      return 'Opening balance cannot be negative';
    }
    return null;
  },
),
                          ],
                        ),
                        SizedBox(height: isPhone ? 16 : 24),

                        _FormCard(
                          title: 'Location & Banking Details',
                          isDark: isDark,
                          isPhone: isPhone,
                          children: [
                            _ResponsiveSupplierRow(
                              isPhone: isPhone,
                              flexes: const [2, 1],
                              children: [
                              _SupplierField(
  controller: _addressCtrl,
  label: 'Billing / Dispatch Address',
  hint: 'Full physical address...',
  icon: Icons.location_on_rounded,
  maxLines: 2,
  keyboardType: TextInputType.multiline,
  validator: (value) {
    final address = value?.trim() ?? '';

    if (address.isEmpty) return null;

    if (!RegExp(r"^[a-zA-Z0-9\s,./#'-]+$").hasMatch(address)) {
      return 'Address contains invalid characters';
    }

    return null;
  },
),
                                _SupplierField(
                                  controller: _stateCtrl,
                                  label: 'State / Region',
                                  hint: 'e.g. Maharashtra',
                                  icon: Icons.map_rounded,
                                ),
                              ],
                            ),
                            const SizedBox(height: 18),
                           _SupplierField(
  controller: _bankDetailsCtrl,
  label: 'Bank Account & NEFT Details',
  hint: 'Bank Name, Account #, IFSC, Branch...',
  icon: Icons.account_balance_rounded,
  maxLines: 2,
  keyboardType: TextInputType.multiline,
  validator: (value) {
    final details = value?.trim() ?? '';

    if (details.isEmpty) return null;

    if (!RegExp(r"^[a-zA-Z0-9\s,./#'-]+$").hasMatch(details)) {
      return 'Bank details contain invalid characters';
    }

    return null;
  },
),
                            const SizedBox(height: 18),
                            _SupplierField(
                              controller: _notesCtrl,
                              label: 'Internal Notes',
                              hint: 'Special discounts, delivery preferences, contract remarks...',
                              icon: Icons.note_alt_rounded,
                              maxLines: 2,
                              keyboardType: TextInputType.multiline,
                            ),
                          ],
                        ),
                        SizedBox(height: isPhone ? 24 : 40),

                        SizedBox(
                          width: double.infinity,
                          child: AppShortcut(
                            actionId: 'save',
                            onPressed: (_isSaving || formState.isLoading) ? null : _save,
                            child: ElevatedButton(
                              onPressed: (_isSaving || formState.isLoading) ? null : _save,
                              style: ElevatedButton.styleFrom(
                                padding: EdgeInsets.symmetric(vertical: isPhone ? 15 : 18),
                                backgroundColor: AppColors.primary,
                                foregroundColor: Colors.white,
                                shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
                              ),
                              child: (_isSaving || formState.isLoading)
                                  ? const SizedBox(width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white))
                                  : Text(saveBtnText, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 16)),
                            ),
                          ),
                        ),
                        const SizedBox(height: 20),
                      ],
                    ),
                  ),
                ),
              ),
            );
          },
        ),
      ),
    );
  }

  Future<void> _save() async {
    if (_isSaving) return;
    if (_phoneDuplicateError != null) {
      setState(() => _phoneDuplicateError = null);
    }
    if (!_formKey.currentState!.validate()) return;

    setState(() => _isSaving = true);
    try {
      final businessId = ref.read(activeBusinessIdProvider);
      final rawPhone = _phoneCtrl.text.trim();
      if (rawPhone.isNotEmpty) {
        final phoneTaken = await ref.read(supplierRepositoryProvider).isPhoneNumberTaken(
          rawPhone,
          businessId,
          excludeSupplierId: widget.supplier?.id,
        );
        if (!mounted) return;
        if (phoneTaken) {
          setState(() => _phoneDuplicateError = 'Mobile number already exists.');
          _formKey.currentState?.validate();
          AppAlert.error(ref, 'Mobile number already exists.');
          ScaffoldMessenger.of(context).showSnackBar(
            const SnackBar(content: Text('Mobile number already exists.'), backgroundColor: Colors.red),
          );
          return;
        }
      }

      final openingBal = double.tryParse(_openingBalanceCtrl.text.trim()) ?? 0;
      final supplier = SupplierModel(
        id: widget.supplier?.id,
        businessId: businessId,
        name: _nameCtrl.text.trim(),
        companyName: _companyCtrl.text.trim().isEmpty ? null : _companyCtrl.text.trim(),
        contactPerson: _contactPersonCtrl.text.trim().isEmpty ? null : _contactPersonCtrl.text.trim(),
        phone: _phoneCtrl.text.trim().isEmpty ? null : _phoneCtrl.text.trim(),
        email: _emailCtrl.text.trim().isEmpty ? null : _emailCtrl.text.trim(),
        address: _addressCtrl.text.trim().isEmpty ? null : _addressCtrl.text.trim(),
        state: _stateCtrl.text.trim().isEmpty ? null : _stateCtrl.text.trim(),
        gstNumber: _gstCtrl.text.trim().isEmpty ? null : _gstCtrl.text.trim().toUpperCase(),
        pan: _panCtrl.text.trim().isEmpty ? null : _panCtrl.text.trim().toUpperCase(),
        paymentTerms: _paymentTermsCtrl.text.trim().isEmpty ? null : _paymentTermsCtrl.text.trim(),
        creditLimit: double.tryParse(_creditLimitCtrl.text.trim()) ?? 0,
        openingBalance: openingBal,
        balance: widget.supplier?.balance ?? openingBal,
        bankDetails: _bankDetailsCtrl.text.trim().isEmpty ? null : _bankDetailsCtrl.text.trim(),
        notes: _notesCtrl.text.trim().isEmpty ? null : _notesCtrl.text.trim(),
        isActive: widget.supplier?.isActive ?? true,
      );

      final success = await ref.read(supplierFormProvider.notifier).saveSupplier(supplier);
      if (!mounted) return;

      if (success) {
        final msg = isEditing ? 'Supplier updated successfully' : 'Supplier registered successfully';
        AppAlert.success(ref, msg);
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text(msg), backgroundColor: AppColors.success),
        );
        Navigator.pop(context, true);
      } else {
        final error = ref.read(supplierFormProvider).error;
        final msg = error?.toString().replaceFirst('Exception: ', '') ??
            'Unable to save supplier. Please try again.';
        AppAlert.error(ref, msg);
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text(msg), backgroundColor: Colors.red),
        );
      }
    } finally {
      if (mounted) {
        setState(() => _isSaving = false);
      }
    }
  }
}

class _ResponsiveSupplierRow extends StatelessWidget {
  final bool isPhone;
  final List<Widget> children;
  final List<int>? flexes;

  const _ResponsiveSupplierRow({
    required this.isPhone,
    required this.children,
    this.flexes,
  });

  @override
  Widget build(BuildContext context) {
    if (isPhone) {
      return Column(
        children: [
          for (int i = 0; i < children.length; i++) ...[
            if (i > 0) const SizedBox(height: 18),
            children[i],
          ],
        ],
      );
    }
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        for (int i = 0; i < children.length; i++) ...[
          if (i > 0) const SizedBox(width: 16),
          Expanded(
            flex: flexes != null && flexes!.length > i ? flexes![i] : 1,
            child: children[i],
          ),
        ],
      ],
    );
  }
}

class _FormCard extends StatelessWidget {
  final String title;
  final List<Widget> children;
  final bool isDark;
  final bool isPhone;

  const _FormCard({
    required this.title,
    required this.children,
    required this.isDark,
    this.isPhone = false,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: EdgeInsets.all(isPhone ? 16 : 24),
      decoration: BoxDecoration(
        color: isDark ? AppColors.darkCard : Colors.white,
        borderRadius: BorderRadius.circular(isPhone ? 18 : 24),
        border: Border.all(color: isDark ? AppColors.darkBorder : AppColors.lightBorder, width: 1.5),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            title,
            style: TextStyle(
              fontSize: isPhone ? 15 : 16,
              fontWeight: FontWeight.w800,
              letterSpacing: -0.2,
            ),
          ),
          SizedBox(height: isPhone ? 16 : 20),
          ...children,
        ],
      ),
    );
  }
}

class _SupplierField extends StatelessWidget {
  final TextEditingController controller;
  final String label;
  final String hint;
  final IconData icon;
  final int maxLines;
  final TextInputType? keyboardType;
  final String? Function(String?)? validator;
  final String? helperText;
  final List<TextInputFormatter>? inputFormatters;
  final int? maxLength;
  final TextCapitalization textCapitalization;
  const _SupplierField({
    required this.controller,
    required this.label,
    required this.hint,
    required this.icon,
    this.maxLines = 1,
    this.keyboardType,
    this.validator,
    this.helperText,
    this.inputFormatters,
    this.maxLength,
    this.textCapitalization = TextCapitalization.none,
  });

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final isMultiline = maxLines > 1;
    final effectiveKeyboardType = isMultiline
        ? TextInputType.multiline
        : (keyboardType ?? TextInputType.text);
    final effectiveInputAction = isMultiline ? null : TextInputAction.next;

    return TextFormField(
      controller: controller,
      maxLines: maxLines,
      maxLength: maxLength,
      textCapitalization: textCapitalization,
      keyboardType: effectiveKeyboardType,
      inputFormatters: inputFormatters,
      textInputAction: effectiveInputAction,
      validator: validator,
      style: const TextStyle(fontSize: 15, fontWeight: FontWeight.w600),
      decoration: InputDecoration(
        labelText: label,
        hintText: hint,
        helperText: helperText,
        prefixIcon: Icon(icon, size: 20, color: AppColors.primary.withValues(alpha: 0.7)),
        fillColor: isDark ? Colors.white.withValues(alpha: 0.03) : AppColors.lightBg,
      ),
    );
  }
}

class _SupplierUpperCaseTextFormatter extends TextInputFormatter {
  @override
  TextEditingValue formatEditUpdate(
    TextEditingValue oldValue,
    TextEditingValue newValue,
  ) {
    return newValue.copyWith(
      text: newValue.text.toUpperCase(),
      selection: newValue.selection,
    );
  }
}
