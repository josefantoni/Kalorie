//
//  L10n.swift
//  Kalorie
//
//  Created by Josef Antoni on 29.06.2026.
//

import Foundation

enum L10n {
    enum Common {
        static var ok: String { String(localized: "common_ok") }
        static var privacyPolicy: String { String(localized: "common_privacyPolicy") }
        static var errorUnknown: String { String(localized: "common_error_unknown") }
        static var errorUnknownMessage: String { String(localized: "common_error_unknown_message") }
        static var errorOffline: String { String(localized: "common_error_offline") }
        static var errorOfflineMessage: String { String(localized: "common_error_offline_message") }
        static var buttonFavourite: String { String(localized: "common_button_favourite") }
        static var buttonDelete: String { String(localized: "common_button_delete") }
        static var buttonYes: String { String(localized: "common_button_yes") }
        static var buttonNo: String { String(localized: "common_button_no") }
        static var buttonCancel: String { String(localized: "common_button_cancel") }
        static var buttonDone: String { String(localized: "common_button_done") }
        static var unitGrams: String { String(localized: "common_unit_grams") }
        static var unitKcal: String { String(localized: "common_unit_kcal") }
        static var unitKilojoules: String { String(localized: "common_unit_kilojoules") }
        static var unitMillilitres: String { String(localized: "common_unit_millilitres") }
        static var alcoholicDrinkLabel: String { String(localized: "common_alcoholicDrink_label") }
        static var alcoholicDrinkExplanation: String { String(localized: "common_alcoholicDrink_explanation") }
    }

    enum Auth {
        static var errorSignInFailed: String { String(localized: "auth_error_signInFailed") }
        static var buttonRetry: String { String(localized: "auth_button_retry") }
        static var mergingMessage: String { String(localized: "auth_mergingMessage") }
    }

    enum UpdateRequired {
        static var title: String { String(localized: "updateRequired_title") }
        static var message: String { String(localized: "updateRequired_message") }
        static var button: String { String(localized: "updateRequired_button") }
    }

    enum Account {
        static var navigationTitle: String { String(localized: "account_navigationTitle") }
        static var anonymousDescription: String { String(localized: "account_anonymous_description") }
        static var buttonSignOut: String { String(localized: "account_button_signOut") }
        static var buttonSignInWithApple: String { String(localized: "account_button_signInWithApple") }
        static var buttonSignInWithGoogle: String { String(localized: "account_button_signInWithGoogle") }
        static var buttonDeleteAccount: String { String(localized: "account_button_deleteAccount") }
        static var buttonReauthenticate: String { String(localized: "account_button_reauthenticate") }
        static var dataAttribution: String { String(localized: "account_dataAttribution") }
        static var ciqualAttribution: String { String(localized: "account_ciqualAttribution") }
        static var signInProviderApple: String { String(localized: "account_signInProvider_apple") }
        static var signInProviderGoogle: String { String(localized: "account_signInProvider_google") }
        static var errorSignInFailed: String { String(localized: "account_error_signInFailed") }
        static var errorAccountExistsWithApple: String { String(localized: "account_error_accountExistsWithApple") }
        static var errorAccountExistsWithGoogle: String { String(localized: "account_error_accountExistsWithGoogle") }
        static var errorSignOutFailed: String { String(localized: "account_error_signOutFailed") }
        static var errorDeleteFailed: String { String(localized: "account_error_deleteFailed") }
        static var errorDeleteRequiresRecentLogin: String { String(localized: "account_error_deleteRequiresRecentLogin") }
        static var signedInDefaultName: String { String(localized: "account_signedIn_defaultName") }
        static var alertDeleteConfirmTitle: String { String(localized: "account_alert_deleteConfirmTitle") }
        static var alertDeleteConfirmMessage: String { String(localized: "account_alert_deleteConfirmMessage") }
        static var alertSignOutConfirmTitle: String { String(localized: "account_alert_signOutConfirmTitle") }
        static var alertReauthenticateTitle: String { String(localized: "account_alert_reauthenticateTitle") }
        static var linkInfoApple: String { String(localized: "account_linkInfo_apple") }
        static var linkInfoBoth: String { String(localized: "account_linkInfo_both") }
        static var linkInfoGoogle: String { String(localized: "account_linkInfo_google") }
        static var pillLink: String { String(localized: "account_pill_link") }
        static var alertLinkSuccessApple: String { String(localized: "account_alert_linkSuccessApple") }
        static var alertLinkSuccessGoogle: String { String(localized: "account_alert_linkSuccessGoogle") }
        static var buttonLinkWithApple: String { String(localized: "account_button_linkWithApple") }
        static var buttonLinkWithGoogle: String { String(localized: "account_button_linkWithGoogle") }
        static var errorLinkAlreadyLinked: String { String(localized: "account_error_linkAlreadyLinked") }
        static var errorLinkCredentialOfAnotherAccount: String { String(localized: "account_error_linkCredentialBelongsToAnotherAccount") }
        static var errorLinkEmailBelongsToAnotherAccount: String { String(localized: "account_error_linkEmailBelongsToAnotherAccount") }
        static var errorLinkMergeInProgress: String { String(localized: "account_error_linkMergeInProgress") }
        static var errorWrongAccount: String { String(localized: "account_error_wrongAccount") }
    }

    enum Dashboard {
        static var buttonSettings: String { String(localized: "dashboard_button_settings") }
        static var buttonCopy: String { String(localized: "dashboard_button_copy") }
        static var copyButton: String { String(localized: "dashboard_copy_button") }
        static var copyDay: String { String(localized: "dashboard_copy_day") }
        static var copyMeal: String { String(localized: "dashboard_copy_meal") }
        static func copyMessage(name: String) -> String {
            String(format: String(localized: "dashboard_copy_message"), name)
        }
        static var sectionUnassignedFoods: String { String(localized: "dashboard_section_unassignedFoods") }
        static var signInSpotlightTitle: String { String(localized: "dashboard_signInSpotlight_title") }
        static var signInSpotlightMessage: String { String(localized: "dashboard_signInSpotlight_message") }
        static var signInSpotlightActionSignIn: String { String(localized: "dashboard_signInSpotlight_actionSignIn") }
        static var reviewPromptTitle: String { String(localized: "reviewPrompt_title") }
        static var reviewPromptBody: String {
            String(format: String(localized: "reviewPrompt_body"), String(localized: "reviewPrompt_storeName_appStore"))
        }
        static var reviewPromptActionRate: String { String(localized: "reviewPrompt_actionRate") }
        static var reviewPromptActionNotNow: String { String(localized: "reviewPrompt_actionNotNow") }
        static var emptyTitle: String { String(localized: "dashboard_empty_title") }
        static var emptyDescription: String { String(localized: "dashboard_empty_description") }
        static var emptyTitlePast: String { String(localized: "dashboard_empty_title_past") }
        static var emptyDescriptionPast: String { String(localized: "dashboard_empty_description_past") }
        static var emptyTitleFuture: String { String(localized: "dashboard_empty_title_future") }
        static var emptyDescriptionFuture: String { String(localized: "dashboard_empty_description_future") }
        static var emptyAddFood: String { String(localized: "dashboard_empty_addFood") }
        static var confirmDeleteFood: String { String(localized: "dashboard_confirm_deleteFood") }
        static var errorDeleteFailed: String { String(localized: "dashboard_error_deleteFailed") }
        static var errorCopyFailed: String { String(localized: "dashboard_error_copyFailed") }
        static var errorMoveFailed: String { String(localized: "dashboard_error_moveFailed") }
        static var errorWeightSaveFailed: String { String(localized: "dashboard_error_weightSaveFailed") }
        static func weightA11yValue(_ value: String) -> String {
            String(format: String(localized: "dashboard_weight_a11yValue"), value)
        }
        static var goalSetGoal: String { String(localized: "dashboard_goal_setGoal") }
        static var goalA11yEmpty: String { String(localized: "dashboard_goal_a11yEmpty") }
        static var goalBadge: String { String(localized: "dashboard_goal_badge") }
        static func goalA11yValue(_ value: String) -> String {
            String(format: String(localized: "dashboard_goal_a11yValue"), value)
        }
        static var weightA11yEmpty: String { String(localized: "dashboard_weight_a11yEmpty") }
        static var emptyWeigh: String { String(localized: "dashboard_empty_weigh") }
        static var weightBadgeLog: String { String(localized: "dashboard_weight_badgeLog") }
        static var weightBadgeEdit: String { String(localized: "dashboard_weight_badgeEdit") }
        static var weightEnter: String { String(localized: "dashboard_weight_enter") }
        static var weightPickerWhole: String { String(localized: "dashboard_weight_pickerWhole") }
        static var weightPickerTenths: String { String(localized: "dashboard_weight_pickerTenths") }
    }

    enum WeightHistory {
        static var title: String { String(localized: "weightHistory_title") }
        static var rangeWeek: String { String(localized: "weightHistory_range_week") }
        static var rangeMonth: String { String(localized: "weightHistory_range_month") }
        static var rangeYear: String { String(localized: "weightHistory_range_year") }
        static var confirmDelete: String { String(localized: "weightHistory_confirm_delete") }
        static var errorLoadFailed: String { String(localized: "weightHistory_error_loadFailed") }
        static var errorDeleteFailed: String { String(localized: "weightHistory_error_deleteFailed") }
        static var emptyTitle: String { String(localized: "weightHistory_empty_title") }
        static var emptyMessage: String { String(localized: "weightHistory_empty_message") }
        static var previousPeriod: String { String(localized: "weightHistory_previousPeriod") }
        static var nextPeriod: String { String(localized: "weightHistory_nextPeriod") }
    }

    enum AddFood {
        static func searchPlaceholder(example: String) -> String {
            String(format: String(localized: "addFood_search_placeholder"), example)
        }
        static var searchExamples: [String] {
            [
                String(localized: "addFood_search_example_01"),
                String(localized: "addFood_search_example_02"),
                String(localized: "addFood_search_example_03"),
                String(localized: "addFood_search_example_04"),
                String(localized: "addFood_search_example_05"),
                String(localized: "addFood_search_example_06"),
                String(localized: "addFood_search_example_07"),
                String(localized: "addFood_search_example_08")
            ]
        }
        static var cameraPermissionAlert: String { String(localized: "addFood_camera_permissionAlert") }
        static var noResults: String { String(localized: "addFood_noResults") }
        static var searchFailed: String { String(localized: "addFood_searchFailed") }
        static var searchTooShort: String { String(localized: "addFood_searchTooShort") }
        static var sectionSearchResults: String { String(localized: "addFood_section_searchResults") }
        static var sectionExternalResults: String { String(localized: "addFood_section_externalResults") }
        static var sectionFavourites: String { String(localized: "addFood_section_favourites") }
        static var sectionRecommended: String { String(localized: "addFood_section_recommended") }
        static var contributionHintMessage: String { String(localized: "addFood_contributionHint_message") }
        static var contributionHintHide: String { String(localized: "addFood_contributionHint_hide") }
        static var sectionMyCreatedMeals: String { String(localized: "addFood_section_myCreatedMeals") }
        static var fieldBarcodeTitle: String { String(localized: "addFood_field_barcode_title") }
        static var fieldNameTitle: String { String(localized: "addFood_field_name_title") }
        static var fieldNamePlaceholder: String { String(localized: "addFood_field_name_placeholder") }
        static var fieldCzechNameTitle: String { String(localized: "addFood_field_czechName_title") }
        static var fieldSlovakNameTitle: String { String(localized: "addFood_field_slovakName_title") }
        static var fieldEnglishNameTitle: String { String(localized: "addFood_field_englishName_title") }
        static func fieldOriginalNameTitle(title: String) -> String {
            String(format: String(localized: "addFood_field_originalName_title"), title)
        }
        static var fieldWeight: String { String(localized: "addFood_field_weight") }
        static var fieldEnergyKJ: String { String(localized: "addFood_field_energyKJ") }
        static var fieldCaloriesPer100g: String { String(localized: "addFood_field_caloriesPer100g") }
        static var fieldCaloriesPer100ml: String { String(localized: "addFood_field_caloriesPer100ml") }
        static var fieldMeasure: String { String(localized: "addFood_field_measure") }
        static var fieldProtein: String { String(localized: "addFood_field_protein") }
        static var fieldCarbs: String { String(localized: "addFood_field_carbs") }
        static var fieldCarbsSugar: String { String(localized: "addFood_field_carbsSugar") }
        static var fieldFiber: String { String(localized: "addFood_field_fiber") }
        static var fieldFat: String { String(localized: "addFood_field_fat") }
        static var fieldFatSaturated: String { String(localized: "addFood_field_fatSaturated") }
        static var fieldFatUnsaturated: String { String(localized: "addFood_field_fatUnsaturated") }
        static var fieldSalt: String { String(localized: "addFood_field_salt") }
        static var fieldAlcoholByVolume: String { String(localized: "addFood_field_alcoholByVolume") }
        static var buttonAdd: String { String(localized: "addFood_button_add") }
        static var errorInvalidCode: String { String(localized: "addFood_error_invalidCode") }
        static var errorInvalidName: String { String(localized: "addFood_error_invalidName") }
        static var errorInvalidCalories: String { String(localized: "addFood_error_invalidCalories") }
        static var errorInvalidAlcoholByVolume: String { String(localized: "addFood_error_invalidAlcoholByVolume") }
        static var errorInvalidWeight: String { String(localized: "addFood_error_invalidWeight") }
        static var errorBarcodeNotFound: String { String(localized: "addFood_error_barcodeNotFound") }
        static var errorItemAlreadyExists: String { String(localized: "addFood_error_itemAlreadyExists") }
        static var errorLoadFailed: String { String(localized: "addFood_error_loadFailed") }
        static var errorFavouriteFailed: String { String(localized: "addFood_error_favouriteFailed") }
        static var sectionMySubmissions: String { String(localized: "addFood_section_mySubmissions") }
        static var modeSearch: String { String(localized: "addFood_mode_search") }
        static var modeNewItem: String { String(localized: "addFood_mode_newItem") }
        static var modeCreateMeal: String { String(localized: "addFood_mode_createMeal") }
        static var navigationTitleSearch: String { String(localized: "addFood_navigationTitle_search") }
        static var navigationTitleNewItem: String { String(localized: "addFood_navigationTitle_newItem") }
        static var submissionPending: String { String(localized: "addFood_submission_pending") }
        static var submissionRejected: String { String(localized: "addFood_submission_rejected") }
        static var submissionSubmitted: String { String(localized: "addFood_submission_submitted") }
        static var submissionSubmittedMessage: String { String(localized: "addFood_submission_submittedMessage") }
        static func submissionRejectedReason(reason: String) -> String {
            String(format: String(localized: "addFood_submission_rejectedReason"), reason)
        }
        static var confirmWithdrawSubmission: String { String(localized: "addFood_confirm_withdrawSubmission") }
        static var errorWithdrawSubmissionFailed: String { String(localized: "addFood_error_withdrawSubmissionFailed") }
        static var buttonScanNutritionLabel: String { String(localized: "addFood_button_scanNutritionLabel") }
        static var nutritionLabelNothingRecognized: String { String(localized: "addFood_nutritionLabel_nothingRecognized") }
        static var nutritionLabelPromptBody: String { String(localized: "addFood_nutritionLabel_promptBody") }
        static var nutritionLabelDeniedMessage: String { String(localized: "addFood_nutritionLabel_deniedMessage") }
        static var nutritionLabelUnsupportedMessage: String { String(localized: "addFood_nutritionLabel_unsupportedMessage") }
        static var nutritionLabelCameraIdleHint: String { String(localized: "addFood_nutritionLabel_cameraIdleHint") }
        static var nutritionLabelBarcodeScanAccessibility: String { String(localized: "addFood_nutritionLabel_barcodeScanAccessibility") }
        static var buttonOpenSettings: String { String(localized: "addFood_button_openSettings") }
        static var buttonAddManually: String { String(localized: "addFood_button_addManually") }
        static var buttonAddFoodManually: String { String(localized: "addFood_button_addFoodManually") }
        static var warningMissingBarcode: String { String(localized: "addFood_warning_missingBarcode") }
        static var confirmMissingBarcode: String { String(localized: "addFood_confirm_missingBarcode") }
        static var fieldBarcodeMissingLabel: String { String(localized: "addFood_field_barcode_missingLabel") }
    }

    enum Moderation {
        static var sectionTitle: String { String(localized: "moderation_section_title") }
        static var queueTitle: String { String(localized: "moderation_queue_title") }
        static var queueEmpty: String { String(localized: "moderation_queue_empty") }
        static var queueCollision: String { String(localized: "moderation_queue_collision") }
        static var photosTitle: String { String(localized: "moderation_photos_title") }
        static var photosEmpty: String { String(localized: "moderation_photos_empty") }
        static var photoSuggestionTitle: String { String(localized: "moderation_photoSuggestion_title") }
        static var photoSuggestionItemMissing: String { String(localized: "moderation_photoSuggestion_itemMissing") }
        static var buttonApprove: String { String(localized: "moderation_button_approve") }
        static var buttonReject: String { String(localized: "moderation_button_reject") }
        static var buttonSave: String { String(localized: "moderation_button_save") }
        static var buttonSaveAndResolve: String { String(localized: "moderation_button_saveAndResolve") }
        static var rejectReasonPlaceholder: String { String(localized: "moderation_reject_reasonPlaceholder") }
        static var errorReasonRequired: String { String(localized: "moderation_error_reasonRequired") }
        static var editorTitle: String { String(localized: "moderation_editor_title") }
        static var editorSearchPlaceholder: String { String(localized: "moderation_editor_searchPlaceholder") }
        static var errorAlreadyExists: String { String(localized: "moderation_error_alreadyExists") }
        static var errorAlreadyResolved: String { String(localized: "moderation_error_alreadyResolved") }
        static var errorChangedSinceReview: String { String(localized: "moderation_error_changedSinceReview") }
        static var errorItemChangedSinceLoad: String { String(localized: "moderation_error_itemChangedSinceLoad") }
        static var reportsTitle: String { String(localized: "moderation_reports_title") }
        static var reportsEmpty: String { String(localized: "moderation_reports_empty") }
        static var similarItemsSectionTitle: String { String(localized: "moderation_similarItems_title") }
        static var similarItemsEmpty: String { String(localized: "moderation_similarItems_empty") }
        static var responseTitle: String { String(localized: "moderation_response_title") }
        static var responseSend: String { String(localized: "moderation_response_send") }

        static func responseReportAccepted(locale: String) -> String {
            localized("moderation_response_report_accepted", locale: locale)
        }

        static func responsePhotoAccepted(locale: String) -> String {
            localized("moderation_response_photo_accepted", locale: locale)
        }

        private static func localized(_ key: String, locale: String) -> String {
            guard
                let path = Bundle.main.path(forResource: locale, ofType: "lproj"),
                let bundle = Bundle(path: path)
            else { return Bundle.main.localizedString(forKey: key, value: nil, table: nil) }
            return bundle.localizedString(forKey: key, value: nil, table: nil)
        }
    }

    enum FoodItemReport {
        static var buttonReport: String { String(localized: "foodItemReport_button_report") }
        static var buttonAlreadyReported: String { String(localized: "foodItemReport_button_alreadyReported") }
        static var alertTitle: String { String(localized: "foodItemReport_alert_title") }
        static var alertPlaceholder: String { String(localized: "foodItemReport_alert_placeholder") }
        static var buttonSend: String { String(localized: "foodItemReport_button_send") }
        static var errorReasonRequired: String { String(localized: "foodItemReport_error_reasonRequired") }
        static var errorReasonTooLong: String { String(localized: "foodItemReport_error_reasonTooLong") }
    }

    enum FoodPortion {
        static var sectionTitle: String { String(localized: "foodPortion_section_title") }
        static var buttonAdd: String { String(localized: "foodPortion_button_add") }
        static var fieldNameTitle: String { String(localized: "foodPortion_field_namePlaceholder") }
        static var errorInvalidName: String { String(localized: "foodPortion_error_invalidName") }
        static var errorInvalidGrams: String { String(localized: "foodPortion_error_invalidGrams") }
        static var errorTooMany: String { String(localized: "foodPortion_error_tooMany") }
        static var quickAddPiece: String { String(localized: "foodPortion_quickAdd_piece") }
        static var quickAddPackage: String { String(localized: "foodPortion_quickAdd_package") }
        static var quickAddSpoon: String { String(localized: "foodPortion_quickAdd_spoon") }
    }

    enum MyPortions {
        static var title: String { String(localized: "myPortions_title") }
        static var empty: String { String(localized: "myPortions_empty") }
        static var buttonSave: String { String(localized: "myPortions_button_save") }
        static var errorSaveFailed: String { String(localized: "myPortions_error_saveFailed") }
        static var errorDeleteFailed: String { String(localized: "myPortions_error_deleteFailed") }
    }

    enum MyCreatedMeal {
        static var titleNew: String { String(localized: "myCreatedMeal_title_new") }
        static var titleEdit: String { String(localized: "myCreatedMeal_title_edit") }
        static var hintMessage: String { String(localized: "myCreatedMeal_hint_message") }
        static var fieldNameTitle: String { String(localized: "myCreatedMeal_field_name_title") }
        static var fieldNamePlaceholder: String { String(localized: "myCreatedMeal_field_name_placeholder") }
        static var sectionIngredients: String { String(localized: "myCreatedMeal_section_ingredients") }
        static var confirmCreate: String { String(localized: "myCreatedMeal_confirm_create") }
        static var confirmUpdate: String { String(localized: "myCreatedMeal_confirm_update") }
        static var confirmDelete: String { String(localized: "myCreatedMeal_confirm_delete") }
        static var errorSaveFailed: String { String(localized: "myCreatedMeal_error_saveFailed") }
        static var errorDeleteFailed: String { String(localized: "myCreatedMeal_error_deleteFailed") }
        static var buttonSave: String { String(localized: "myCreatedMeal_button_save") }
        static var buttonEdit: String { String(localized: "myCreatedMeal_button_edit") }
        static var buttonDelete: String { String(localized: "myCreatedMeal_button_delete") }
        static var sectionCatalogue: String { String(localized: "myCreatedMeal_section_catalogue") }
        static func searchPlaceholder(example: String) -> String {
            String(format: String(localized: "myCreatedMeal_search_placeholder"), example)
        }
    }

    enum Notifications {
        static var announcementGoals202612Action: String { String(localized: "notifications_announcement_goals_2026_12_action") }
        static var announcementGoals202612Title: String { String(localized: "notifications_announcement_goals_2026_12_title") }
        static var announcementGoals202612Body: String { String(localized: "notifications_announcement_goals_2026_12_body") }
        static var announcementStats202701Action: String { String(localized: "notifications_announcement_stats_2027_01_action") }
        static var announcementStats202701Title: String { String(localized: "notifications_announcement_stats_2027_01_title") }
        static var announcementStats202701Body: String { String(localized: "notifications_announcement_stats_2027_01_body") }
        static var bellAccessibility: String { String(localized: "notifications_bell_accessibility") }
        static var title: String { String(localized: "notifications_title") }
        static var empty: String { String(localized: "notifications_empty") }
        static var kindSubmission: String { String(localized: "notifications_kind_submission") }
        static var kindReport: String { String(localized: "notifications_kind_report") }
        static var kindPhoto: String { String(localized: "notifications_kind_photo") }
        static var userKindReport: String { String(localized: "notifications_user_kind_report") }
        static var userKindPhoto: String { String(localized: "notifications_user_kind_photo") }
        static var userReportMessage: String { String(localized: "notifications_user_report_message") }
        static var userPhotoMessage: String { String(localized: "notifications_user_photo_message") }
        static var userReasonTitle: String { String(localized: "notifications_user_reason_title") }
        static var userWithdrawButton: String { String(localized: "notifications_user_withdraw_button") }
        static var userWithdrawConfirmTitle: String { String(localized: "notifications_user_withdraw_confirm_title") }
        static var userUnreadAccessibility: String { String(localized: "notifications_user_unread_accessibility") }
        static var userStatusPending: String { String(localized: "notifications_user_status_pending") }
        static var userStatusResolved: String { String(localized: "notifications_user_status_resolved") }
        static var userStatusApproved: String { String(localized: "notifications_user_status_approved") }
        static var userStatusRejected: String { String(localized: "notifications_user_status_rejected") }
        static var userStatusTitle: String { String(localized: "notifications_user_status_title") }
        static var userResponseTitle: String { String(localized: "notifications_user_response_title") }
        static var userHide: String { String(localized: "notifications_user_hide") }
        static var userHideConfirmTitle: String { String(localized: "notifications_user_hide_confirm_title") }

        static func userResolvedAt(_ date: String) -> String {
            String(format: String(localized: "notifications_user_resolved_at"), date)
        }

        static func userSentAt(_ date: String) -> String {
            String(format: String(localized: "notifications_user_sent_at"), date)
        }
    }

    enum FoodPhoto {
        static var title: String { String(localized: "foodPhoto_title") }
        static var actionTake: String { String(localized: "foodPhoto_action_take") }
        static var actionChoose: String { String(localized: "foodPhoto_action_choose") }
        static var actionShow: String { String(localized: "foodPhoto_action_show") }
        static var accessibilityEnlarge: String { String(localized: "foodPhoto_accessibility_enlarge") }
        static var accessibilityRetake: String { String(localized: "foodPhoto_accessibility_retake") }
        static var errorRequired: String { String(localized: "foodPhoto_error_required") }
        static var errorUploadFailed: String { String(localized: "foodPhoto_error_uploadFailed") }
        static var suggestionAdd: String { String(localized: "foodPhoto_suggestion_add") }
        static var suggestionAwaiting: String { String(localized: "foodPhoto_suggestion_awaiting") }
        static var suggestionErrorSendFailed: String { String(localized: "foodPhoto_suggestion_errorSendFailed") }
    }

    enum FoodConsumedDetail {
        static var labelTime: String { String(localized: "foodConsumedDetail_label_time") }
        static var labelMealType: String { String(localized: "foodConsumedDetail_label_mealType") }
        static var buttonSave: String { String(localized: "foodConsumedDetail_button_save") }
        static var mealTypeUnassigned: String { String(localized: "foodConsumedDetail_mealType_unassigned") }
    }

    enum FoodQuantity {
        static var sectionNutrition: String { String(localized: "foodQuantity_section_nutrition") }
        static var unitHundredGrams: String { String(localized: "foodQuantity_unit_hundredGrams") }
        static var unitGrams: String { String(localized: "foodQuantity_unit_grams") }
        static var unitMillilitres: String { String(localized: "foodQuantity_unit_millilitres") }
        static var unitHundredMillilitres: String { String(localized: "foodQuantity_unit_hundredMillilitres") }
        static var inputGrams: String { String(localized: "foodQuantity_input_grams") }
        static var buttonAdd: String { String(localized: "foodQuantity_button_add") }
        static var buttonMyPortions: String { String(localized: "foodQuantity_button_myPortions") }
        static var labelMealType: String { String(localized: "foodQuantity_label_mealType") }
        static var mealTypeUnassigned: String { String(localized: "foodQuantity_mealType_unassigned") }
        static var calories: String { String(localized: "foodQuantity_macro_calories") }
        static var protein: String { String(localized: "foodQuantity_macro_protein") }
        static var carbs: String { String(localized: "foodQuantity_macro_carbs") }
        static var fat: String { String(localized: "foodQuantity_macro_fat") }
        static var fiber: String { String(localized: "foodQuantity_macro_fiber") }
        static var errorInvalidQuantity: String { String(localized: "foodQuantity_error_invalidQuantity") }
    }

    enum Onboarding {
        static var loadingAccessibility: String { String(localized: "onboarding_a11y_loading") }
        static var buttonSkip: String { String(localized: "onboarding_button_skip") }
        static var buttonConfirmSkip: String { String(localized: "onboarding_button_confirmSkip") }
        static var goalAlertTitle: String { String(localized: "onboarding_goalAlert_title") }
        static var goalAlertMessage: String { String(localized: "onboarding_goalAlert_message") }
        static var finishedGreeting: String { String(localized: "onboarding_finished_greeting") }
        static var welcomeGreeting: String { String(localized: "onboarding_welcome_greeting") }
        static var welcomeIntroGoal: String { String(localized: "onboarding_welcome_introGoal") }
        static var welcomeButton: String { String(localized: "onboarding_welcome_button") }
        static var welcomeFootnote: String { String(localized: "onboarding_welcome_footnote") }
        static var bodyDataNavigationTitle: String { String(localized: "onboarding_bodyData_navigationTitle") }
        static var buttonContinue: String { String(localized: "onboarding_button_continue") }

        static func stepIndicator(_ step: Int, of count: Int) -> String {
            String(format: String(localized: "onboarding_stepIndicator"), step, count)
        }
    }

    enum Goals {
        static var infoNoGoalMessage: String { String(localized: "goals_info_noGoalMessage") }
        static var infoEaten: String { String(localized: "goals_info_eaten") }
        static var infoGoal: String { String(localized: "goals_info_goal") }
        static var infoRemaining: String { String(localized: "goals_info_remaining") }
        static var infoOver: String { String(localized: "goals_info_over") }
        static var infoDonutNote: String { String(localized: "goals_info_donutNote") }
        static var infoButtonSet: String { String(localized: "goals_info_buttonSet") }
        static var infoButtonEdit: String { String(localized: "goals_info_buttonEdit") }
        static var navigationTitle: String { String(localized: "goals_navigationTitle") }
        static var footerCurrent: String { String(localized: "goals_footer_current") }
        static var footerBody: String { String(localized: "goals_footer_body") }
        static var sectionCurrent: String { String(localized: "goals_section_current") }
        static var sectionBody: String { String(localized: "goals_section_body") }
        static var sectionActivity: String { String(localized: "goals_section_activity") }
        static var fieldNewKcal: String { String(localized: "goals_field_newKcal") }
        static var macroModePercent: String { String(localized: "goals_macroMode_percent") }
        static var macroModeGrams: String { String(localized: "goals_macroMode_grams") }
        static var fieldSex: String { String(localized: "goals_field_sex") }
        static var sexMale: String { String(localized: "goals_sex_male") }
        static var sexFemale: String { String(localized: "goals_sex_female") }
        static var fieldBirthYear: String { String(localized: "goals_field_birthYear") }
        static var fieldHeight: String { String(localized: "goals_field_height") }
        static var fieldWeight: String { String(localized: "goals_field_weight") }
        static var errorPercentSum: AttributedString {
            let text = String(format: String(localized: "goals_error_percentSum"))
            return (try? AttributedString(markdown: text)) ?? AttributedString(text)
        }
        static var hintMacroModeIncomplete: String { String(localized: "goals_hint_macroModeIncomplete") }
        static var hintMacroModeNeedsKcal: String { String(localized: "goals_hint_macroModeNeedsKcal") }
        static var activitySedentary: String { String(localized: "goals_activity_sedentary") }
        static var activityLight: String { String(localized: "goals_activity_light") }
        static var activityModerate: String { String(localized: "goals_activity_moderate") }
        static var activityHigh: String { String(localized: "goals_activity_high") }
        static var activityVeryHigh: String { String(localized: "goals_activity_veryHigh") }
        static var activitySedentaryDetail: String { String(localized: "goals_activity_sedentary_detail") }
        static var activityLightDetail: String { String(localized: "goals_activity_light_detail") }
        static var activityModerateDetail: String { String(localized: "goals_activity_moderate_detail") }
        static var activityHighDetail: String { String(localized: "goals_activity_high_detail") }
        static var activityVeryHighDetail: String { String(localized: "goals_activity_veryHigh_detail") }
        static var activityScaleLow: String { String(localized: "goals_activity_scaleLow") }
        static var activityScaleHigh: String { String(localized: "goals_activity_scaleHigh") }
        static var estimateBmr: String { String(localized: "goals_estimate_bmr") }
        static var estimateExpenditure: String { String(localized: "goals_estimate_expenditure") }
        static var estimateHint: String { String(localized: "goals_estimate_hint") }
        static var estimateDisclaimer: String { String(localized: "goals_estimate_disclaimer") }
        static var variantGain: String { String(localized: "goals_variant_gain") }
        static var variantMaintain: String { String(localized: "goals_variant_maintain") }
        static var variantLose: String { String(localized: "goals_variant_lose") }
        static var variantRaised: String { String(localized: "goals_variant_raised") }
        static var buttonSave: String { String(localized: "goals_button_save") }
        static var buttonEnd: String { String(localized: "goals_button_end") }
        static var saveTitle: String { String(localized: "goals_save_title") }
        static var saveMessage: String { String(localized: "goals_save_message") }
        static var endTitle: String { String(localized: "goals_end_title") }
        static var endMessage: String { String(localized: "goals_end_message") }
        static var errorSaveFailed: String { String(localized: "goals_error_saveFailed") }
        static var muscleFocus: String { String(localized: "goals_muscleFocus") }
        static var muscleFocusSpotlightTitle: String { String(localized: "goals_muscleFocusSpotlight_title") }
        static var muscleFocusSpotlightMessage: String { String(localized: "goals_muscleFocusSpotlight_message") }
        static var editableHint: String { String(localized: "goals_editableHint") }
        static func macroPercentOfGoal(_ value: String) -> String {
            String(format: String(localized: "goals_macro_percentOfGoal"), value)
        }
        static func errorKcalOutsideVariants(_ lower: String, _ upper: String) -> String {
            String(format: String(localized: "goals_error_kcalOutsideVariants"), lower, upper)
        }
        static var kcalOutsideVariantsAdvice: String { String(localized: "goals_kcalOutsideVariants_advice") }
        static var kcalOutsideVariantsAccept: String { String(localized: "goals_kcalOutsideVariants_accept") }
        static func gramsKcal(_ value: String) -> String {
            String(format: String(localized: "goals_gramsKcal"), value)
        }
    }

    enum Settings {
        static var navigationTitle: String { String(localized: "settings_navigationTitle") }
        static var sectionMealLayout: String { String(localized: "settings_section_mealLayout") }
        static var sectionOther: String { String(localized: "settings_section_other") }
        static var sectionBodyWeight: String { String(localized: "settings_section_bodyWeight") }
        static var bodyWeightShow: String { String(localized: "settings_bodyWeight_show") }
        static var bodyWeightUnit: String { String(localized: "settings_bodyWeight_unit") }
        static var heightUnit: String { String(localized: "settings_height_unit") }
        static var sectionDailyGoal: String { String(localized: "settings_section_dailyGoal") }
        static var dailyGoalShow: String { String(localized: "settings_dailyGoal_show") }
        static var goalPercentShow: String { String(format: String(localized: "settings_goalPercent_show")) }
        static var goalBarsShow: String { String(localized: "settings_goalBars_show") }
        static var errorSaveFailed: String { String(localized: "settings_error_saveFailed") }
        static var fieldNewMealTitle: String { String(localized: "settings_field_newMeal_placeholder") }
        static var datePickerFrom: String { String(localized: "settings_datePicker_from") }
        static var datePickerTo: String { String(localized: "settings_datePicker_to") }
        static var buttonCreate: String { String(localized: "settings_button_create") }
        static var buttonEdit: String { String(localized: "settings_button_edit") }
        static var buttonEditDone: String { String(localized: "settings_button_editDone") }
        static var buttonFeedback: String { String(localized: "settings_button_feedback") }
        static var buttonRate: String { String(localized: "settings_button_rate") }
        static var buttonSupport: String { String(localized: "settings_button_support") }
        static var supportSubtitle: String { String(localized: "settings_support_subtitle") }
        static var feedbackNoMailTitle: String { String(localized: "settings_feedback_noMail_title") }
        static var feedbackNoMailCopy: String { String(localized: "settings_feedback_noMail_copy") }
        static func feedbackNoMailMessage(_ email: String) -> String {
            String(format: String(localized: "settings_feedback_noMail_message"), email)
        }
        static var errorEmptyName: String { String(localized: "settings_error_emptyName") }
        static var errorDuplicateName: String { String(localized: "settings_error_duplicateName") }
        static var errorTimeConflict: String { String(localized: "settings_error_timeConflict") }
        static var errorDurationTooShort: String { String(localized: "settings_error_durationTooShort") }
        static var errorDeleteError: String { String(localized: "settings_error_deleteError") }
        static var errorLastMealType: String { String(localized: "settings_error_lastMealType") }
        static var errorUnexpected: String { String(localized: "settings_error_unexpected") }
    }

    enum Support {
        static var intro: String { String(localized: "support_intro") }
        static var thankYouDismiss: String { String(localized: "support_thankYou_dismiss") }
        static var thankYouMessageSmall: String { String(localized: "support_thankYou_message_small") }
        static var thankYouMessageMedium: String { String(localized: "support_thankYou_message_medium") }
        static var thankYouMessageLarge: String { String(localized: "support_thankYou_message_large") }
        static var pendingMessage: String { String(localized: "support_pending_message") }
        static var errorProductsUnavailable: String { String(localized: "support_error_productsUnavailable") }
        static var errorPurchaseFailed: String { String(localized: "support_error_purchaseFailed") }
        static func productTitle(_ productId: String) -> String {
            switch productId {
            case "tip_small": String(localized: "support_product_tip_small")
            case "tip_medium": String(localized: "support_product_tip_medium")
            default: String(localized: "support_product_tip_large")
            }
        }
    }

    enum Export {
        static var navigationTitle: String { String(localized: "export_navigationTitle") }
        static var datePickerFrom: String { String(localized: "export_datePicker_from") }
        static var datePickerTo: String { String(localized: "export_datePicker_to") }
        static var pickerFormat: String { String(localized: "export_picker_format") }
        static var formatPdf: String { String(localized: "export_format_pdf") }
        static var formatExcel: String { String(localized: "export_format_excel") }
        static var buttonExport: String { String(localized: "export_button_export") }
        static func reportTitle(_ interval: String) -> String {
            String(format: String(localized: "export_report_title"), interval)
        }
        static var noEntries: String { String(localized: "export_report_noEntries") }
        static var subtotal: String { String(localized: "export_report_subtotal") }
        static var dayTotal: String { String(localized: "export_report_dayTotal") }
        static var columnFood: String { String(localized: "export_column_food") }
        static var columnAmount: String { String(localized: "export_column_amount") }
        static var columnCalories: String { String(localized: "export_column_calories") }
        static var columnEnergyKJ: String { String(localized: "export_column_energyKJ") }
        static var columnProtein: String { String(localized: "export_column_protein") }
        static var columnCarbohydrate: String { String(localized: "export_column_carbohydrate") }
        static var columnSugars: String { String(localized: "export_column_sugars") }
        static var columnFat: String { String(localized: "export_column_fat") }
        static var columnSaturatedFat: String { String(localized: "export_column_saturatedFat") }
        static var columnUnsaturatedFat: String { String(localized: "export_column_unsaturatedFat") }
        static var columnFibre: String { String(localized: "export_column_fibre") }
        static var columnSalt: String { String(localized: "export_column_salt") }
    }

    enum DefaultMeals {
        static var breakfast: String { String(localized: "defaultMeals_breakfast") }
        static var secondBreakfast: String { String(localized: "defaultMeals_secondBreakfast") }
        static var lunch: String { String(localized: "defaultMeals_lunch") }
        static var snack: String { String(localized: "defaultMeals_snack") }
        static var dinner: String { String(localized: "defaultMeals_dinner") }

        static func name(forKey key: String) -> String? {
            switch key {
            case "breakfast": breakfast
            case "secondBreakfast": secondBreakfast
            case "lunch": lunch
            case "snack": snack
            case "dinner": dinner
            default: nil
            }
        }
    }
}
