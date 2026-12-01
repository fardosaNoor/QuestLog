package ca.sfu.QuestLog;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;

class ProfileBadgePersistenceTest {

    private AppUserRepository userRepository;
    private UserProfileRepository profileRepository;
    private TaskRepository taskRepository;
    private StreakService streakService;
    private ProfilePhotoService photoService;
    private OwnedItemRepository ownedItemRepository;

    private ProfileController controller;
    private Authentication authentication;
    private Model model;

    private AppUser user;
    private UserProfile profile;

    @BeforeEach
    void setUp() {

        userRepository = mock(AppUserRepository.class);
        profileRepository = mock(UserProfileRepository.class);
        taskRepository = mock(TaskRepository.class);
        streakService = mock(StreakService.class);
        photoService = mock(ProfilePhotoService.class);
        ownedItemRepository = mock(OwnedItemRepository.class);

        controller = new ProfileController(
                userRepository,
                profileRepository,
                taskRepository,
                streakService,
                photoService,
                ownedItemRepository
        );

        authentication = mock(Authentication.class);
        model = mock(Model.class);
        user = mock(AppUser.class);

        // Simulate a logged-in student
        when(authentication.getName())
                .thenReturn("student@example.com");

        when(user.getEmail())
                .thenReturn("student@example.com");

        when(user.getId()).thenReturn(1L);

        when(userRepository.findByEmail("student@example.com"))
                .thenReturn(Optional.of(user));

        profile = new UserProfile(1L);

        when(profileRepository.findById(1L))
                .thenReturn(Optional.of(profile));

        when(taskRepository.findByStudentEmail(
                "student@example.com"))
                .thenReturn(List.of());

        when(ownedItemRepository.findByStudentEmail(
                "student@example.com"))
                .thenReturn(List.of());
    }

    // TEST 1: A previously earned badge remains unlocked
    @Test
    void earnedBadgeStaysUnlockedWhenProgressDrops() {

        profile.setFirstQuestEarned(true);
        profile.setSevenDayStreakEarned(true);
        profile.setTaskMasterEarned(true);

        // Student no longer has completed tasks or a streak
        when(streakService.getCurrentStreak(
                "student@example.com"))
                .thenReturn(0);

        controller.viewProfile(authentication, model);

        assertTrue(profile.isFirstQuestEarned());
        assertTrue(profile.isSevenDayStreakEarned());
        assertTrue(profile.isTaskMasterEarned());

        verify(model).addAttribute(
                "firstQuestUnlocked", true);

        verify(model).addAttribute(
                "sevenDayStreakUnlocked", true);

        verify(model).addAttribute(
                "taskMasterUnlocked", true);

        // Nothing needs to be saved again
        verify(profileRepository, never())
                .save(any(UserProfile.class));
    }

    // TEST 2: Reaching 7 days earns a permanent badge
    @Test
    void sevenDayStreakIsSavedWhenEarned() {

        when(streakService.getCurrentStreak(
                "student@example.com"))
                .thenReturn(7);

        controller.viewProfile(authentication, model);

        assertTrue(profile.isSevenDayStreakEarned());

        verify(profileRepository).save(profile);

        verify(model).addAttribute(
                "sevenDayStreakUnlocked", true);
    }

    // TEST 3: A streak badge stays unlocked on a later visit
    @Test
    void streakBadgeRemainsUnlockedOnNextVisit() {

        when(streakService.getCurrentStreak(
                "student@example.com"))
                .thenReturn(7, 0);

        // First visit: student earns the badge
        controller.viewProfile(authentication, model);

        assertTrue(profile.isSevenDayStreakEarned());

        // Second visit: streak has reset to zero
        controller.viewProfile(authentication, model);

        assertTrue(profile.isSevenDayStreakEarned());

        verify(model, times(2)).addAttribute(
                "sevenDayStreakUnlocked", true);

        // Badge is saved only when first earned
        verify(profileRepository, times(1))
                .save(profile);
    }
}
