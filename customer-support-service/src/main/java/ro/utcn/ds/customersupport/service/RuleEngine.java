package ro.utcn.ds.customersupport.service;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Component
public class RuleEngine {
    public record Rule(String id, List<String> cues, String answer) {}

    private static final List<Rule> RULES = List.of(
        new Rule("password", List.of("parola", "password"),
            "Dacă ai uitat parola, contactează administratorul. Resetarea automată a parolei nu este disponibilă în aplicație."),
        new Rule("logout", List.of("deconect", "logout", "ies din cont"),
            "Folosește butonul Deconectează-te din meniul lateral pentru a închide sesiunea."),
        new Rule("login", List.of("autentific", "login", "conectez"),
            "Deschide pagina Autentificare și introdu numele de utilizator și parola contului tău."),
        new Rule("register", List.of("inregistr", "creez cont", "crea cont", "cont nou"),
            "Folosește pagina Înregistrare pentru a crea un cont de client, apoi autentifică-te."),
        new Rule("profile", List.of("profil", "date personale"),
            "În meniul Profilul meu poți modifica numele, numele de utilizator și adresa de email."),
        new Rule("add_device", List.of("adauga dispozitiv", "adaug dispozitiv", "adaug un dispozitiv", "crea dispozitiv", "dispozitiv nou"),
            "Un administrator poate adăuga un dispozitiv din Toate dispozitivele. Clientul poate vedea doar dispozitivele asociate contului său."),
        new Rule("assign_device", List.of("asocia dispozitiv", "asociez dispozitiv", "atribuie dispozitiv", "asociere"),
            "Administratorul deschide detaliile dispozitivului, alege utilizatorul și salvează asocierea."),
        new Rule("my_devices", List.of("dispozitivele mele", "lista dispozitivelor", "vad dispozitive", "vezi dispozitive"),
            "Deschide Dispozitivele mele pentru lista dispozitivelor asociate contului tău."),
        new Rule("consumption", List.of("istoric", "grafic", "consum pe ore", "consum orar"),
            "În Istoric consum alegi dispozitivul și data pentru a vedea consumul agregat pe ore."),
        new Rule("threshold", List.of("consum maxim", "prag", "limita de consum"),
            "Pragul de consum maxim este configurat pentru fiecare dispozitiv în kWh pe oră. Alerta apare când suma orei depășește pragul."),
        new Rule("alerts", List.of("notificare", "alerta", "depasire"),
            "Alertele de depășire apar în aplicație în timp real când ești conectat. După reconectare, ultimele alerte sunt încărcate din istoric.")
    );

    public Optional<Rule> match(String question) {
        String text = normalize(question);
        return RULES.stream().filter(rule -> rule.cues().stream().anyMatch(text::contains)).findFirst();
    }

    public List<Rule> rules() { return RULES; }

    private String normalize(String value) {
        String ascii = Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return ascii.replace('ș', 's').replace('ț', 't').replace('ş', 's').replace('ţ', 't');
    }
}
