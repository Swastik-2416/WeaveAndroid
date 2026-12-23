package com.c3team21.weave

import android.content.res.Configuration
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.util.Locale

internal val languages=mapOf("en" to "English","hi" to "हिंदी","bn" to "বাংলা","ta" to "தமிழ்","te" to "తెలుగు",
    "as" to "অসমীয়া","mr" to "मराठी","gu" to "ગુજરાતી","kn" to "ಕನ್ನಡ")

@Composable internal fun LanguageResources(code:String,content:@Composable ()->Unit) {
    val context=LocalContext.current
    val config=LocalConfiguration.current
    val resources=remember(context,config,code) {
        val localized=Configuration(config).apply { setLocale(Locale.forLanguageTag(code)) }
        context.createConfigurationContext(localized).resources
    }
    CompositionLocalProvider(LocalResources provides resources,content=content)
}

@Composable internal fun LanguageOptions(m:WeaveModel) {
    Text(ui("Select your preferred language for the app interface."),color=colors.onSurfaceVariant)
    Surface(shape=MaterialTheme.shapes.large,modifier=Modifier.padding(top=16.dp)) {
        Column(Modifier.selectableGroup()) {
            languages.forEach { (code,name) ->
                val selected=m.language==code
                ListItem(headlineContent={Text(name)},supportingContent=if(code=="en") null else {
                    { Text(Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH)) }
                },trailingContent={RadioButton(selected,null)},
                    modifier=Modifier.selectable(selected,role=Role.RadioButton) { m.selectLanguage(code) })
            }
        }
    }
}

// Keep navigation identifiers and stored values stable when the display language changes.
@Composable internal fun ui(label:String):String {
    val resource=when(label) {
        "A cradle of literature, cinema, and spiritual thought. Bengal gave rise to Tagore's poetry and Durga Puja." -> R.string.ui_a_cradle_of_literature_cinema_and_spiritual_thought_bengal_gav
        "About" -> R.string.ui_about
        "About Weave" -> R.string.ui_about_weave
        "Account & profile" -> R.string.ui_account_profile
        "Activity & history" -> R.string.ui_activity_history
        "Add" -> R.string.ui_add
        "Add a detail (optional)" -> R.string.ui_add_a_detail_optional
        "Add cover photo" -> R.string.ui_add_cover_photo
        "Add custom" -> R.string.ui_add_custom
        "Add or edit" -> R.string.ui_add_or_edit
        "Additional details" -> R.string.ui_additional_details
        "All Collections" -> R.string.ui_all_collections
        "App details" -> R.string.ui_app_details
        "Assamese" -> R.string.ui_assamese
        "At least 8 characters" -> R.string.ui_at_least_8_characters
        "Back" -> R.string.ui_back
        "Be the first to start one — it lasts up to 48h." -> R.string.ui_be_the_first_to_start_one_it_lasts_up_to_48h
        "Bengali" -> R.string.ui_bengali
        "Bio" -> R.string.ui_bio
        "Block" -> R.string.ui_block
        "Blocked users" -> R.string.ui_blocked_users
        "Bookmark" -> R.string.ui_bookmark
        "Build" -> R.string.ui_build
        "Buzz" -> R.string.ui_buzz
        "Cancel" -> R.string.ui_cancel
        "Category" -> R.string.ui_category
        "Celebrating Indian Culture" -> R.string.ui_celebrating_indian_culture
        "Change password" -> R.string.ui_change_password
        "Change photo" -> R.string.ui_change_photo
        "Chats" -> R.string.ui_chats
        "Close" -> R.string.ui_close
        "Community" -> R.string.ui_community
        "Community guidelines" -> R.string.ui_community_guidelines
        "Community name" -> R.string.ui_community_name
        "Confirm" -> R.string.ui_confirm
        "Confirm new password" -> R.string.ui_confirm_new_password
        "Contact us" -> R.string.ui_contact_us
        "Continue" -> R.string.ui_continue
        "Create Event" -> R.string.ui_create_event
        "Create community" -> R.string.ui_create_community
        "Create post" -> R.string.ui_create_post
        "Created" -> R.string.ui_created
        "Cultural preferences" -> R.string.ui_cultural_preferences
        "Current city" -> R.string.ui_current_city
        "Current password" -> R.string.ui_current_password
        "Delete" -> R.string.ui_delete
        "Delete account" -> R.string.ui_delete_account
        "Delete community" -> R.string.ui_delete_community
        "Delete event?" -> R.string.ui_delete_event
        "Delete group chat" -> R.string.ui_delete_group_chat
        "Description" -> R.string.ui_description
        "Details" -> R.string.ui_details
        "Discard" -> R.string.ui_discard
        "Discard changes?" -> R.string.ui_discard_changes
        "Discard profile changes?" -> R.string.ui_discard_profile_changes
        "Done" -> R.string.ui_done
        "Drafts" -> R.string.ui_drafts
        "East India" -> R.string.ui_east_india
        "Edit Community" -> R.string.ui_edit_community
        "Edit Event" -> R.string.ui_edit_event
        "Edit profile" -> R.string.ui_edit_profile
        "Email" -> R.string.ui_email
        "Email support" -> R.string.ui_email_support
        "Event name" -> R.string.ui_event_name
        "Filters" -> R.string.ui_filters
        "Follow" -> R.string.ui_follow
        "Followers" -> R.string.ui_followers
        "Following" -> R.string.ui_following
        "Frequently asked questions" -> R.string.ui_frequently_asked_questions
        "Gujarati" -> R.string.ui_gujarati
        "Help & support" -> R.string.ui_help_support
        "Hide password" -> R.string.ui_hide_password
        "Hindi" -> R.string.ui_hindi
        "Home" -> R.string.ui_home
        "Home to classical Hindustani music, Kathak dance, Mughal architecture, and the vibrant colours of Holi and Diwali." -> R.string.ui_home_to_classical_hindustani_music_kathak_dance_mughal_archite
        "Hometown" -> R.string.ui_hometown
        "Host" -> R.string.ui_host
        "How do I change my language?" -> R.string.ui_how_do_i_change_my_language
        "How do I connect with others?" -> R.string.ui_how_do_i_connect_with_others
        "How do I create a post?" -> R.string.ui_how_do_i_create_a_post
        "How do I delete my account?" -> R.string.ui_how_do_i_delete_my_account
        "InTown" -> R.string.ui_intown
        "Information & support" -> R.string.ui_information_support
        "Interests" -> R.string.ui_interests
        "Join Group" -> R.string.ui_join_group
        "Joined" -> R.string.ui_joined
        "Kannada" -> R.string.ui_kannada
        "Keep browsing" -> R.string.ui_keep_browsing
        "Keep editing" -> R.string.ui_keep_editing
        "Known for its colourful folk art, Garba and Dandiya dances, and rich desert culture." -> R.string.ui_known_for_its_colourful_folk_art_garba_and_dandiya_dances_and_
        "Language" -> R.string.ui_language
        "Launch Pod" -> R.string.ui_launch_pod
        "Leave" -> R.string.ui_leave
        "Legal" -> R.string.ui_legal
        "Liked Events" -> R.string.ui_liked_events
        "Location" -> R.string.ui_location
        "Manage Members" -> R.string.ui_manage_members
        "Marathi" -> R.string.ui_marathi
        "Mark as resolution" -> R.string.ui_mark_as_resolution
        "Message" -> R.string.ui_message
        "Messages" -> R.string.ui_messages
        "Met" -> R.string.ui_met
        "More options" -> R.string.ui_more_options
        "Name" -> R.string.ui_name
        "Native state" -> R.string.ui_native_state
        "New Community" -> R.string.ui_new_community
        "New password" -> R.string.ui_new_password
        "No accounts followed yet." -> R.string.ui_no_accounts_followed_yet
        "No answers yet" -> R.string.ui_no_answers_yet
        "No past events created." -> R.string.ui_no_past_events_created
        "No past events joined." -> R.string.ui_no_past_events_joined
        "No posts yet." -> R.string.ui_no_posts_yet
        "North India" -> R.string.ui_north_india
        "Not now" -> R.string.ui_not_now
        "Notable art forms" -> R.string.ui_notable_art_forms
        "One number" -> R.string.ui_one_number
        "One special character" -> R.string.ui_one_special_character
        "One uppercase letter" -> R.string.ui_one_uppercase_letter
        "Open source licenses" -> R.string.ui_open_source_licenses
        "PDF document" -> R.string.ui_pdf_document
        "Participants" -> R.string.ui_participants
        "Password" -> R.string.ui_password
        "Passwords match" -> R.string.ui_passwords_match
        "Past events" -> R.string.ui_past_events
        "People you may know" -> R.string.ui_people_you_may_know
        "Permanently delete your account?" -> R.string.ui_permanently_delete_your_account
        "Post" -> R.string.ui_post
        "Post as answer" -> R.string.ui_post_as_answer
        "Posts" -> R.string.ui_posts
        "Privacy & policies" -> R.string.ui_privacy_policies
        "Privacy policy" -> R.string.ui_privacy_policy
        "Profile" -> R.string.ui_profile
        "Query" -> R.string.ui_query
        "Question" -> R.string.ui_question
        "Read more" -> R.string.ui_read_more
        "Remove" -> R.string.ui_remove
        "Reply" -> R.string.ui_reply
        "Report" -> R.string.ui_report
        "Report event" -> R.string.ui_report_event
        "Report message" -> R.string.ui_report_message
        "Reset" -> R.string.ui_reset
        "Rich in Carnatic music, Bharatanatyam, ancient temple architecture, and classical literature." -> R.string.ui_rich_in_carnatic_music_bharatanatyam_ancient_temple_architectu
        "Save changes" -> R.string.ui_save_changes
        "Save username" -> R.string.ui_save_username
        "Saved" -> R.string.ui_saved
        "Search" -> R.string.ui_search
        "Search by name or username" -> R.string.ui_search_by_name_or_username
        "See Group" -> R.string.ui_see_group
        "Select your preferred language for the app interface." -> R.string.ui_select_your_preferred_language_for_the_app_interface
        "Send feedback" -> R.string.ui_send_feedback
        "Settings" -> R.string.ui_settings
        "Share" -> R.string.ui_share
        "Share event" -> R.string.ui_share_event
        "Share profile" -> R.string.ui_share_profile
        "Show password" -> R.string.ui_show_password
        "Sign in" -> R.string.ui_sign_in
        "Sign in to Weave" -> R.string.ui_sign_in_to_weave
        "Sign out" -> R.string.ui_sign_out
        "Similar Events" -> R.string.ui_similar_events
        "South India" -> R.string.ui_south_india
        "Spoken languages" -> R.string.ui_spoken_languages
        "Start a Pod" -> R.string.ui_start_a_pod
        "Story of the Day" -> R.string.ui_story_of_the_day
        "Submit report" -> R.string.ui_submit_report
        "Tamil" -> R.string.ui_tamil
        "Telugu" -> R.string.ui_telugu
        "Terms of service" -> R.string.ui_terms_of_service
        "The Folk Library" -> R.string.ui_the_folk_library
        "The plan" -> R.string.ui_the_plan
        "This action is permanent" -> R.string.ui_this_action_is_permanent
        "Thread" -> R.string.ui_thread
        "Turn the page to begin  ›" -> R.string.ui_turn_the_page_to_begin
        "Unblock" -> R.string.ui_unblock
        "Upcoming Events" -> R.string.ui_upcoming_events
        "Update password" -> R.string.ui_update_password
        "Use current location" -> R.string.ui_use_current_location
        "Username" -> R.string.ui_username
        "Username is available" -> R.string.ui_username_is_available
        "Username is taken" -> R.string.ui_username_is_taken
        "Verify and continue" -> R.string.ui_verify_and_continue
        "Version" -> R.string.ui_version
        "West India" -> R.string.ui_west_india
        "What stays" -> R.string.ui_what_stays
        "Where are you meeting?" -> R.string.ui_where_are_you_meeting
        "Whispers of a culture, carried across generations." -> R.string.ui_whispers_of_a_culture_carried_across_generations
        "You can change your username twice every 30 days." -> R.string.ui_you_can_change_your_username_twice_every_30_days
        "Your cultural interests" -> R.string.ui_your_cultural_interests
        "My communities" -> R.string.ui_my_communities
        "Saved stories" -> R.string.ui_saved_stories
        "Unfollow" -> R.string.ui_unfollow
        "Create your first post" -> R.string.ui_create_your_first_post
        "No bookmarked posts yet." -> R.string.ui_no_bookmarked_posts_yet
        else -> return label
    }
    return androidx.compose.ui.res.stringResource(resource)
}
