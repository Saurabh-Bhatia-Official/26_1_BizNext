// lib/features/auth/providers/auth_provider.dart

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';
import '../../../core/constants/app_constants.dart';
import '../../../core/providers/theme_provider.dart';
import '../../../core/security/token_service.dart';
import '../models/business_model.dart';
import '../models/user_model.dart';
import '../repositories/auth_repository.dart';

final splashCompleteProvider = StateProvider<bool>((ref) => false);
final showOnboardingProvider = StateProvider<bool>((ref) => false);

// ── Repository Provider ───────────────────────────────────────────────────────
final authRepositoryProvider = Provider<AuthRepository>((ref) => AuthRepository());

// ── Auth State ─────────────────────────────────────────────────────────────────
enum AuthStatus { loading, unauthenticated, authenticated, businessNotSelected }

class AuthState {
  final AuthStatus status;
  final UserModel? user;
  final BusinessModel? activeBusiness;
  final String? token;
  final String? error;

  const AuthState({
    this.status = AuthStatus.loading,
    this.user,
    this.activeBusiness,
    this.token,
    this.error,
  });

  bool get isAuthenticated => user != null;
  bool get hasActiveBusiness => activeBusiness != null;
  bool get hasValidToken => token != null && token!.isNotEmpty;

  AuthState copyWith({
    AuthStatus? status,
    UserModel? user,
    BusinessModel? activeBusiness,
    String? token,
    String? error,
    bool clearError = false,
    bool clearBusiness = false,
    bool clearToken = false,
  }) {
    return AuthState(
      status: status ?? this.status,
      user: user ?? this.user,
      activeBusiness: clearBusiness ? null : (activeBusiness ?? this.activeBusiness),
      token: clearToken ? null : (token ?? this.token),
      error: clearError ? null : (error ?? this.error),
    );
  }
}

// ── Auth Notifier ─────────────────────────────────────────────────────────────
class AuthNotifier extends StateNotifier<AuthState> {
  final AuthRepository _repo;
  final SharedPreferences _prefs;

  AuthNotifier(this._repo, this._prefs) : super(const AuthState()) {
    _restoreSession();
  }

  Future<void> _restoreSession() async {
    final userId = _prefs.getInt(AppConstants.prefUserId);
    final businessId = _prefs.getInt(AppConstants.prefBusinessId);

    if (userId == null) {
      state = state.copyWith(status: AuthStatus.unauthenticated);
      return;
    }

    try {
      final user = await _repo.getUserById(userId);
      if (user == null) {
        await _clearSession();
        return;
      }

      final token = await TokenService.instance.getActiveToken();

      if (businessId != null) {
        final business = await _repo.getBusinessById(businessId);
        state = state.copyWith(
          status: AuthStatus.authenticated,
          user: user,
          activeBusiness: business,
          token: token,
        );
      } else {
        state = state.copyWith(
          status: AuthStatus.businessNotSelected,
          user: user,
          token: token,
        );
      }
    } catch (e) {
      state = state.copyWith(status: AuthStatus.unauthenticated);
    }
  }

  Future<void> reinitialize() async {
    state = state.copyWith(status: AuthStatus.loading);
    await _restoreSession();
  }

  Future<bool> login(String username, String password, {bool rememberMe = true}) async {
    state = state.copyWith(status: AuthStatus.loading, clearError: true);

    try {
      final found = await _repo.login(username, password);
      if (found == null) {
        state = state.copyWith(
          status: AuthStatus.unauthenticated,
          error: 'Invalid username or password.',
        );
        return false;
      }
      final user = found;

      await _prefs.setInt(AppConstants.prefUserId, user.id!);
      if (rememberMe) {
        await _prefs.setBool(AppConstants.prefRememberMe, true);
        await _prefs.setString(AppConstants.prefSavedUsername, user.username);
      } else {
        await _prefs.setBool(AppConstants.prefRememberMe, false);
        await _prefs.remove(AppConstants.prefSavedUsername);
      }

      final businesses = await _repo.getBusinessesForUser(user.id!);
      final bizId = businesses.isNotEmpty ? businesses.first.id! : 1;

      // Generate cryptographically signed session token
      final token = await TokenService.instance.generateAndSaveSessionToken(
        userId: user.id!,
        businessId: bizId,
        username: user.username,
        role: user.role,
      );

      if (businesses.length == 1) {
        await selectBusiness(businesses.first, user: user, token: token);
      } else {
        state = state.copyWith(
          status: AuthStatus.businessNotSelected,
          user: user,
          token: token,
        );
      }
      return true;
    } catch (e) {
      state = state.copyWith(
        status: AuthStatus.unauthenticated,
        error: 'Login failed: ${e.toString()}',
      );
      return false;
    }
  }

  Future<bool> register({
    required String username,
    required String password,
    required String fullName,
    String? email,
    String? phone,
  }) async {
    state = state.copyWith(status: AuthStatus.loading, clearError: true);

    try {
      if (await _repo.isUsernameTaken(username)) {
        state = state.copyWith(
          status: AuthStatus.unauthenticated,
          error: 'Username is already taken.',
        );
        return false;
      }

      await _repo.registerUser(
        username: username,
        password: password,
        fullName: fullName,
        email: email,
        phone: phone,
      );

      state = state.copyWith(
        status: AuthStatus.unauthenticated,
        clearError: true,
      );
      return true;
    } catch (e) {
      state = state.copyWith(
        status: AuthStatus.unauthenticated,
        error: 'Registration failed: ${e.toString()}',
      );
      return false;
    }
  }

  Future<void> selectBusiness(BusinessModel business, {UserModel? user, String? token}) async {
    final u = user ?? state.user!;
    await _prefs.setInt(AppConstants.prefBusinessId, business.id!);
    final activeToken = token ?? await TokenService.instance.generateAndSaveSessionToken(
      userId: u.id!,
      businessId: business.id!,
      username: u.username,
      role: u.role,
    );
    state = state.copyWith(
      status: AuthStatus.authenticated,
      user: u,
      activeBusiness: business,
      token: activeToken,
    );
  }

  Future<bool> createNewBusiness(BusinessModel business) async {
    try {
      await _repo.createBusiness(
        business: business,
        userId: state.user!.id!,
      );
      return true;
    } on FormatException catch (e) {
      state = state.copyWith(error: e.message);
      return false;
    } catch (e) {
      state = state.copyWith(error: 'Failed to create business: ${e.toString()}');
      return false;
    }
  }

  Future<void> switchBusiness(BusinessModel business) async {
    await _prefs.setInt(AppConstants.prefBusinessId, business.id!);
    state = state.copyWith(activeBusiness: business);
  }

  Future<bool> updateActiveBusiness(
    BusinessModel business, {
    bool validatePhone = true,
    bool validateEmail = true,
    bool validateGst = true,
  }) async {
    try {
      final updated = await _repo.updateBusiness(
        business,
        validatePhone: validatePhone,
        validateEmail: validateEmail,
        validateGst: validateGst,
      );
      state = state.copyWith(activeBusiness: updated);
      return true;
    } on FormatException catch (e) {
      state = state.copyWith(error: e.message);
      return false;
    } catch (e) {
      state = state.copyWith(error: 'Failed to update business: ${e.toString()}');
      return false;
    }
  }

  Future<bool> updateProfile(UserModel user, {bool validateEmail = false}) async {
    try {
      final updated = await _repo.updateUser(user, validateEmail: validateEmail);
      state = state.copyWith(user: updated);
      return true;
    } on FormatException catch (e) {
      state = state.copyWith(error: e.message);
      return false;
    } catch (e) {
      state = state.copyWith(error: 'Failed to update profile: ${e.toString()}');
      return false;
    }
  }

  Future<bool> updateBusiness(
    BusinessModel business, {
    bool validatePhone = true,
    bool validateEmail = true,
    bool validateGst = true,
  }) async {
    try {
      await _repo.updateBusiness(
        business,
        validatePhone: validatePhone,
        validateEmail: validateEmail,
        validateGst: validateGst,
      );
      return true;
    } on FormatException catch (e) {
      state = state.copyWith(error: e.message);
      return false;
    } catch (e) {
      state = state.copyWith(error: 'Failed to update business: ${e.toString()}');
      return false;
    }
  }

  Future<bool> deleteBusiness(int businessId) async {
    try {
      await _repo.deleteBusiness(businessId);
      return true;
    } catch (e) {
      state = state.copyWith(error: 'Failed to delete business: ${e.toString()}');
      return false;
    }
  }

  Future<void> goToBusinessSelector() async {
    await _prefs.remove(AppConstants.prefBusinessId);
    state = state.copyWith(
      status: AuthStatus.businessNotSelected,
      clearBusiness: true,
    );
  }

  Future<void> logout() async {
    await _clearSession();
  }

  Future<void> _clearSession() async {
    await TokenService.instance.clearSession();
    await _prefs.remove(AppConstants.prefUserId);
    await _prefs.remove(AppConstants.prefBusinessId);
    state = const AuthState(status: AuthStatus.unauthenticated);
  }

  void clearError() {
    state = state.copyWith(clearError: true);
  }
}

// ── Main Provider ─────────────────────────────────────────────────────────────
final authProvider = StateNotifierProvider<AuthNotifier, AuthState>((ref) {
  final repo = ref.watch(authRepositoryProvider);
  final prefs = ref.watch(sharedPreferencesProvider);
  return AuthNotifier(repo, prefs);
});

// ── Derived Convenience Providers ─────────────────────────────────────────────
final currentUserProvider = Provider<UserModel?>((ref) {
  return ref.watch(authProvider).user;
});

final currentBusinessProvider = Provider<BusinessModel?>((ref) {
  return ref.watch(authProvider).activeBusiness;
});

/// Active business ID — defaults to 1 to avoid null issues
final activeBusinessIdProvider = Provider<int>((ref) {
  return ref.watch(currentBusinessProvider)?.id ?? 1;
});

/// Businesses list for the current user (used by selector screen)
final userBusinessesProvider = FutureProvider.autoDispose<List<BusinessModel>>((ref) async {
  final repo = ref.watch(authRepositoryProvider);
  final user = ref.watch(currentUserProvider);
  if (user == null) return [];
  return repo.getBusinessesForUser(user.id!);
});

/// Active session token provider
final authTokenProvider = Provider<String?>((ref) {
  return ref.watch(authProvider).token;
});
