import { QueryClient } from "@tanstack/react-query";
import axios from "axios";

export const queryClient = new QueryClient({
    defaultOptions : {
        queries : {
            staleTime: 5 * 60 * 1000,

            gcTime: 30 * 60 * 1000,

            retry(failureCount, error: unknown) {

                if (axios.isAxiosError(error) && error.response?.status === 401)
                    return false;

                return failureCount < 2;
            },

            refetchOnWindowFocus: false,

            refetchOnReconnect: true,

            refetchOnMount: false,
        }
    }
});
