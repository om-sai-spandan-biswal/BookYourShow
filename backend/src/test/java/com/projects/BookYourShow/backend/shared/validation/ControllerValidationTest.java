package com.projects.BookYourShow.backend.shared.validation;

import com.projects.BookYourShow.backend.auth.controller.AuthController;
import com.projects.BookYourShow.backend.auth.service.*;
import com.projects.BookYourShow.backend.booking.controller.BookingController;
import com.projects.BookYourShow.backend.booking.service.BookingService;
import com.projects.BookYourShow.backend.movie.controller.*;
import com.projects.BookYourShow.backend.movie.service.MovieService;
import com.projects.BookYourShow.backend.show.controller.*;
import com.projects.BookYourShow.backend.show.service.*;
import com.projects.BookYourShow.backend.theater.controller.*;
import com.projects.BookYourShow.backend.theater.service.*;
import com.projects.BookYourShow.backend.shared.advice.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import java.util.stream.Stream;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ControllerValidationTest {
    private final MovieService movies = mock(MovieService.class);
    private final ShowService shows = mock(ShowService.class);
    private final ShowSeatService showSeats = mock(ShowSeatService.class);
    private final BookingService bookings = mock(BookingService.class);
    private final TheaterService theaters = mock(TheaterService.class);
    private final ScreenService screens = mock(ScreenService.class);
    private final SeatService seats = mock(SeatService.class);
    private final AuthService auth = mock(AuthService.class);
    private final CookieService cookies = mock(CookieService.class);
    private final JwtService jwt = mock(JwtService.class);
    private LocalValidatorFactoryBean validator;
    private MockMvc mvc;

    @BeforeEach void setup() {
        validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(
                new AuthController(auth,cookies,jwt), new BookingController(bookings),
                new MovieAdminController(movies), new MovieBrowseController(shows,movies),
                new ShowAdminController(shows), new ShowController(showSeats),
                new TheaterAdminController(theaters,screens), new ScreenAdminController(screens,seats))
                .setValidator(validator)
                .setControllerAdvice(new GlobalExceptionHandler(),new GlobalResponseHandler())
                .build();
    }
    @AfterEach void closeValidator() { validator.close(); }

    static Stream<Arguments> invalidBodies() {
        return Stream.of(
                Arguments.of("POST","/auth/signup","{}"),
                Arguments.of("POST","/auth/signup","{\"name\":\"Customer\",\"email\":\"bad\",\"rawPassword\":\"password\"}"),
                Arguments.of("POST","/auth/signup","{\"name\":\"Customer\",\"email\":\"a@example.com\",\"rawPassword\":\"short\"}"),
                Arguments.of("POST","/auth/login","{}"),
                Arguments.of("POST","/auth/login","{\"email\":\"\",\"rawPassword\":\"password\"}"),
                Arguments.of("POST","/book","{}"),
                Arguments.of("POST","/book","{\"showSeatIds\":[]}"),
                Arguments.of("POST","/book","{\"showSeatIds\":[null]}"),
                Arguments.of("POST","/book","{\"showSeatIds\":[0,-1]}"),
                Arguments.of("POST","/book","{\"showSeatIds\":[1,1]}"),
                Arguments.of("POST","/admin/movies","{}"),
                Arguments.of("PUT","/admin/movies/1","{\"title\":\"Film\",\"genres\":[],\"duration\":120,\"language\":\"ENGLISH\"}"),
                Arguments.of("POST","/admin/movies","{\"title\":\"Film\",\"genres\":[null],\"duration\":0,\"language\":\"ENGLISH\"}"),
                Arguments.of("POST","/admin/movies","{\"title\":\"Film\",\"genres\":[\"ACTION\"],\"duration\":-1,\"language\":\"ENGLISH\"}"),
                Arguments.of("POST","/admin/shows","{}"),
                Arguments.of("POST","/admin/shows",showBody("2099-11-01T12:00:00","2099-11-01T10:00:00","200")),
                Arguments.of("POST","/admin/shows",showBody("2099-11-01T10:00:00","2099-11-01T10:00:00","200")),
                Arguments.of("POST","/admin/shows",showBody("2000-11-01T10:00:00","2000-11-01T12:00:00","200")),
                Arguments.of("POST","/admin/shows",showBody("2099-11-01T10:00:00","2099-11-01T12:00:00","-1")),
                Arguments.of("POST","/admin/shows",showBody("2099-11-01T10:00:00","2099-11-01T12:00:00","100.001")),
                Arguments.of("POST","/admin/theaters","{}"),
                Arguments.of("PUT","/admin/theaters/1","{\"name\":\"Cinema\",\"city\":\" \",\"address\":\"Road\"}"),
                Arguments.of("POST","/admin/theaters/1/screens","{\"name\":\" \"}"),
                Arguments.of("PUT","/admin/screens/1","{}"),
                Arguments.of("POST","/admin/screens/1/seats","{}"),
                Arguments.of("POST","/admin/screens/1/seats","{\"rowName\":\"A\",\"seatNumber\":0,\"type\":\"REGULAR\"}"),
                Arguments.of("POST","/admin/screens/1/seats/bulk","[]"),
                Arguments.of("POST","/admin/screens/1/seats/bulk","[null]"),
                Arguments.of("POST","/admin/screens/1/seats/bulk","[{}]"),
                Arguments.of("POST","/admin/theaters","{\"name\":\"" + "x".repeat(256) + "\",\"city\":\"Pune\",\"address\":\"Road\"}")
        );
    }
    private static String showBody(String start, String end, String price) {
        return "{\"screenId\":1,\"movieId\":2,\"startTime\":\""+start+"\",\"endTime\":\""+end+"\",\"basePrice\":"+price+"}";
    }
    @ParameterizedTest @MethodSource("invalidBodies")
    void invalidBodiesReturnBadRequestWithoutCallingServices(String method,String path,String body) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method),path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.status").value("400 BAD_REQUEST"));
        verifyNoInteractions(movies,shows,showSeats,bookings,theaters,screens,seats,auth,cookies,jwt);
    }
    static Stream<Arguments> invalidParameters() {
        return Stream.of(
                Arguments.of("GET","/admin/movies/0"), Arguments.of("DELETE","/admin/movies/-1"),
                Arguments.of("GET","/admin/shows/0"), Arguments.of("DELETE","/admin/shows/-1"),
                Arguments.of("GET","/shows/0"), Arguments.of("POST","/book/0/cancel"),
                Arguments.of("PATCH","/admin/theaters/0/activate"), Arguments.of("DELETE","/admin/theaters/-1"),
                Arguments.of("GET","/admin/theaters/0/screens"), Arguments.of("DELETE","/admin/screens/0"),
                Arguments.of("GET","/admin/screens/-1/seats"), Arguments.of("GET","/movies/search/0"),
                Arguments.of("GET","/movies/search?city=Pune"), Arguments.of("GET","/movies/search?city=Pune&title="),
                Arguments.of("GET","/movies/search/all?city=Pune&number=-1"),
                Arguments.of("GET","/movies/search/all?city=Pune&number=invalid"),
                Arguments.of("GET","/movies/search/1/shows?city=Pune&date=invalid"),
                Arguments.of("GET","/movies/search/1/shows?city=Pune"),
                Arguments.of("GET","/movies/search/all")
        );
    }
    @ParameterizedTest @MethodSource("invalidParameters")
    void invalidParametersReturnBadRequestWithoutCallingServices(String method,String path) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method),path)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.status").value("400 BAD_REQUEST"));
        verifyNoInteractions(movies,shows,showSeats,bookings,theaters,screens,seats);
    }
    @Test void blankSearchCityIsRejected() throws Exception {
        mvc.perform(get("/movies/search").param("city"," ").param("title","Film"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(shows);
    }
    @Test void validBulkSeatsReachService() throws Exception {
        mvc.perform(post("/admin/screens/1/seats/bulk").contentType(MediaType.APPLICATION_JSON)
                .content("[{\"rowName\":\"A\",\"seatNumber\":1,\"type\":\"REGULAR\"}]"))
                .andExpect(status().isCreated());
        verify(seats).createSeatsInBulk(eq(1L),anyList());
    }
    @Test void malformedJsonAndInvalidEnumsReturnBadRequest() throws Exception {
        for (String body : new String[]{"{", "null", "{\"title\":\"Film\",\"genres\":[\"INVALID\"],\"duration\":120,\"language\":\"ENGLISH\"}"}) {
            mvc.perform(post("/admin/movies").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(movies);
    }
    @Test void fieldErrorsIncludeUsefulDetails() throws Exception {
        mvc.perform(post("/book").contentType(MediaType.APPLICATION_JSON).content("{\"showSeatIds\":[]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.subErrors[0]").value(org.hamcrest.Matchers.containsString("showSeatIds")));
    }
    @Test void validBookingMovieShowAndSearchReachServices() throws Exception {
        mvc.perform(post("/book").contentType(MediaType.APPLICATION_JSON).content("{\"showSeatIds\":[1,2]}"))
                .andExpect(status().isOk());
        verify(bookings).bookShow(any());
        mvc.perform(post("/admin/movies").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Film\",\"genres\":[\"ACTION\"],\"duration\":120,\"language\":\"ENGLISH\"}"))
                .andExpect(status().isCreated());
        verify(movies).createMovie(any());
        mvc.perform(post("/admin/shows").contentType(MediaType.APPLICATION_JSON)
                .content(showBody("2099-11-01T10:00:00","2099-11-01T12:00:00","0"))).andExpect(status().isCreated());
        verify(shows).createShow(any());
        mvc.perform(get("/movies/search/all").param("city","Pune")).andExpect(status().isOk());
        verify(shows).searchMovieByCity("Pune",0);
    }
    @Test void seatUpdateRejectsInvalidBodyAndId() throws Exception {
        // SeatAdminController currently shares a PUT route shape with ScreenAdminController; test it separately.
        MockMvc seatMvc = MockMvcBuilders.standaloneSetup(new SeatAdminController(seats)).setValidator(validator)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        seatMvc.perform(put("/admin/screens/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        seatMvc.perform(put("/admin/screens/0").contentType(MediaType.APPLICATION_JSON)
                .content("{\"rowName\":\"A\",\"seatNumber\":1,\"type\":\"REGULAR\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(seats);
    }
}
